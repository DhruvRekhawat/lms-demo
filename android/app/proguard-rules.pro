# Ktor's IntelliJ debugger detector references JVM-only management classes
# that don't exist on Android; the code path is never taken on a phone.
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean
-dontwarn org.slf4j.impl.StaticLoggerBinder
