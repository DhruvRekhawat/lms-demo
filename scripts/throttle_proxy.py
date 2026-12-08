#!/usr/bin/env python3
"""A TCP proxy that limits bandwidth and adds latency, for testing sync on a slow network.

    python3 scripts/throttle_proxy.py --listen 8090 --target 127.0.0.1:8080 --kbps 50 --latency-ms 300

Each direction of each connection is limited to --kbps kilobits per second. Point the teacher
phone (or the JVM sync test) at the --listen port. Standard library only. On a laptop hotspot you
can use `tc` or the macOS Network Link Conditioner instead; this is for when neither is handy.
"""
import argparse
import asyncio
import time


async def pipe(reader, writer, bytes_per_sec, latency, label, stats):
    chunk = max(256, bytes_per_sec // 10)
    try:
        while True:
            data = await reader.read(chunk)
            if not data:
                break
            if latency:
                await asyncio.sleep(latency)
            start = time.monotonic()
            writer.write(data)
            await writer.drain()
            stats[label] += len(data)
            # Sleep so this direction averages no more than bytes_per_sec.
            wait = len(data) / bytes_per_sec - (time.monotonic() - start)
            if wait > 0:
                await asyncio.sleep(wait)
    except (ConnectionError, asyncio.CancelledError):
        pass
    finally:
        try:
            writer.close()
        except Exception:
            pass


async def handle(client_reader, client_writer, args, bytes_per_sec):
    host, port = args.target.rsplit(":", 1)
    try:
        server_reader, server_writer = await asyncio.open_connection(host, int(port))
    except OSError as e:
        print(f"cannot reach {args.target}: {e}", flush=True)
        client_writer.close()
        return
    stats = {"up": 0, "down": 0}
    started = time.monotonic()
    latency = args.latency_ms / 1000 / 2  # one way
    await asyncio.gather(
        pipe(client_reader, server_writer, bytes_per_sec, latency, "up", stats),
        pipe(server_reader, client_writer, bytes_per_sec, latency, "down", stats),
    )
    secs = time.monotonic() - started
    print(f"connection: up {stats['up']} B, down {stats['down']} B in {secs:.1f} s", flush=True)


async def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--listen", type=int, default=8090)
    ap.add_argument("--host", default="0.0.0.0")
    ap.add_argument("--target", default="127.0.0.1:8080")
    ap.add_argument("--kbps", type=float, default=50.0, help="kilobits per second, each direction")
    ap.add_argument("--latency-ms", type=int, default=300, help="round-trip latency to add")
    args = ap.parse_args()
    bytes_per_sec = int(args.kbps * 1000 / 8)
    server = await asyncio.start_server(lambda r, w: handle(r, w, args, bytes_per_sec), args.host, args.listen)
    print(f"throttling :{args.listen} -> {args.target} at {args.kbps:g} kbit/s, +{args.latency_ms} ms", flush=True)
    async with server:
        await server.serve_forever()


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        pass
