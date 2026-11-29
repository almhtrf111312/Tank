package com.wortatank.game.net

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class LanManagerTest {
    @Test fun hostAndTwoGuestsExchangeRealTcpPackets() {
        val host = LanManager(); val first = LanManager(); val second = LanManager()
        val hostReceived = CountDownLatch(1); val relayReceived = CountDownLatch(1)
        val hostPacket = AtomicReference<LanPacket>()
        val relayPacket = AtomicReference<LanPacket>()
        val joins = CountDownLatch(2)
        try {
            host.startHost("test", "1234", 3, {}, {}, { packet, _ ->
                if (packet.type == LanPacket.TYPE_FIRE) { hostPacket.set(packet); hostReceived.countDown() }
            })
            var listening = false
            repeat(40) {
                if (!listening) try { Socket("127.0.0.1", LanManager.TCP_PORT).use {}; listening = true }
                catch (_: Exception) { Thread.sleep(50) }
            }
            assertTrue("host TCP socket did not open", listening)
            Thread.sleep(200)
            val error = AtomicReference<String>()
            first.joinRoom("127.0.0.1", onConnected = { joins.countDown() }, onMessage = {}, onError = { error.set(it) })
            second.joinRoom("127.0.0.1", onConnected = { joins.countDown() }, onMessage = {}, onError = { error.set(it) }, onPacket = { packet ->
                if (packet.type == LanPacket.TYPE_FIRE) { relayPacket.set(packet); relayReceived.countDown() }
            })
            assertTrue("guests failed to connect: ${error.get()}", joins.await(5, TimeUnit.SECONDS))
            Thread.sleep(150)
            first.sendPacket(LanPacket.fire(1, .75f, .8f, "shell", 22f))
            assertTrue("host did not receive shot", hostReceived.await(5, TimeUnit.SECONDS))
            assertTrue("second guest did not receive relayed shot", relayReceived.await(5, TimeUnit.SECONDS))
            assertEquals(1, hostPacket.get().idx); assertEquals("shell", relayPacket.get().weaponId)
            val start = LanPacket.start(42, "sky", 3, 100, JSONArray().put("A").put("B").put("C"), true)
            assertTrue(LanPacket.decode(start.encode())!!.teamsMode)
        } finally { first.shutdown(); second.shutdown(); host.shutdown() }
    }
}
