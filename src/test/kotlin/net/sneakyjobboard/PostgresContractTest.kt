package net.sneakyjobboard

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

class PostgresContractTest {
    @Test
    fun `runtime uses only pinned SneakyDB and requires joined classpath`() {
        val build = Files.readString(Path.of("build.gradle.kts"))
        val descriptor = Files.readString(Path.of("src/resources/paper-plugin.yml")).replace("\r\n", "\n")
        assertTrue(build.contains("sneakydb-api:2026.11.17-452c61d0f480"))
        assertFalse(build.contains("sneakypocketbase"))
        assertTrue(descriptor.contains("SneakyDB:\n      load: BEFORE\n      required: true\n      join-classpath: true"))
    }
}
