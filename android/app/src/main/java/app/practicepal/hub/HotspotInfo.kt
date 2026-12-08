package app.practicepal.hub

/**
 * What a student phone needs to reach the teacher's hotspot, carried in the QR the teacher
 * phone shows: `PPHUB1;S:<ssid>;P:<passphrase>;H:<host,host>;O:<port>`.
 */
data class HotspotInfo(val ssid: String, val passphrase: String, val hosts: List<String>, val port: Int) {
    fun toQr(): String = "PPHUB1;S:$ssid;P:$passphrase;H:${hosts.joinToString(",")};O:$port"

    companion object {
        fun parse(text: String): HotspotInfo? {
            if (!text.startsWith("PPHUB1;")) return null
            val fields = text.removePrefix("PPHUB1;").split(';').mapNotNull { part ->
                val i = part.indexOf(':')
                if (i <= 0) null else part.substring(0, i) to part.substring(i + 1)
            }.toMap()
            val ssid = fields["S"]?.takeIf { it.isNotEmpty() } ?: return null
            val pass = fields["P"] ?: return null
            val hosts = fields["H"]?.split(',')?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() } ?: return null
            val port = fields["O"]?.toIntOrNull() ?: return null
            return HotspotInfo(ssid, pass, hosts, port)
        }
    }
}
