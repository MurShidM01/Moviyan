package com.aliedu.app.moviyan.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostGuardTest {

    @Test
    fun blocksLoopbackPrivateAndLocalNames() {
        val blocked = listOf(
            "localhost",
            "api.localhost",
            "127.0.0.1",
            "10.0.0.5",
            "172.16.0.1",
            "172.31.255.254",
            "192.168.1.20",
            "169.254.169.254",
            "100.64.0.1",
            "0.0.0.0",
            "::1",
            "::",
            "::ffff:127.0.0.1",
            "fe80::1",
            "fd00::1",
            "printer.local",
            "router.internal",
            "router",
            "nas.lan",
        )
        blocked.forEach { assertTrue("Expected blocked: $it", isLocalOrPrivateHost(it)) }
    }

    @Test
    fun blocksAlternateIpv4Notation() {
        val blocked = listOf(
            "2130706433",
            "0177.0.0.1",
            "0x7f.0.0.1",
            "0x7f000001",
            "127.1",
            "10.1",
            "192.168.1",
            "0xa.0.0.1",
            "224.0.0.1",
            "255.255.255.255",
        )
        blocked.forEach { assertTrue("Expected blocked: $it", isLocalOrPrivateHost(it)) }
    }

    @Test
    fun blocksIpv6PrivateVariants() {
        val blocked = listOf(
            "::ffff:7f00:1",
            "0:0:0:0:0:ffff:127.0.0.1",
            "::127.0.0.1",
            "::ffff:10.0.0.1",
            "::ffff:192.168.1.1",
            "fec0::1",
            "ff02::1",
            "fe80::1%wlan0",
            "64:ff9b::7f00:1",
        )
        blocked.forEach { assertTrue("Expected blocked: $it", isLocalOrPrivateHost(it)) }
    }

    @Test
    fun allowsPublicHosts() {
        listOf(
            "example.com",
            "8.8.8.8",
            "172.32.0.1",
            "192.169.0.1",
            "100.128.0.1",
            "cdn.moviyan.example",
            "2001:4860:4860::8888",
            "2606:4700:4700::1111",
            "::ffff:8.8.8.8",
        ).forEach { assertFalse("Expected allowed: $it", isLocalOrPrivateHost(it)) }
    }
}
