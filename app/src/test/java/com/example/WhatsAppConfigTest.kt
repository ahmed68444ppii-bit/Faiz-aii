package com.example

import com.example.data.model.ConnectionStatus
import com.example.data.model.LinkedDeviceStatus
import com.example.data.model.WhatsAppConfig
import com.example.data.model.WhatsAppConnectionMode
import com.example.data.network.WhatsAppCloudClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppConfigTest {

    @Test
    fun defaultConfig_isDisconnectedAndDirectMode() {
        val config = WhatsAppConfig()
        assertEquals(ConnectionStatus.DISCONNECTED, config.statusEnum())
        assertEquals(LinkedDeviceStatus.DISCONNECTED, config.linkedStatusEnum())
        assertEquals(WhatsAppConnectionMode.DIRECT_NOTIFICATION, config.modeEnum())
        assertFalse(config.isAnyCloudConnected())
    }

    @Test
    fun linkedDeviceConnected_countsAsCloudConnectedEvenWithoutMetaApi() {
        val config = WhatsAppConfig(
            connectionMode = WhatsAppConnectionMode.LINKED_DEVICE.name,
            linkedStatus = LinkedDeviceStatus.CONNECTED.name,
            linkedPhoneNumber = "967771234567"
        )
        assertEquals(WhatsAppConnectionMode.LINKED_DEVICE, config.modeEnum())
        assertEquals(LinkedDeviceStatus.CONNECTED, config.linkedStatusEnum())
        assertTrue(config.isAnyCloudConnected())
    }

    @Test
    fun pairingPending_doesNotReportConnectedYet() {
        val config = WhatsAppConfig(
            connectionMode = WhatsAppConnectionMode.LINKED_DEVICE.name,
            linkedStatus = LinkedDeviceStatus.PAIRING_PENDING.name,
            linkedPairingCode = "ABCD-EFGH"
        )
        assertEquals(LinkedDeviceStatus.PAIRING_PENDING, config.linkedStatusEnum())
        assertFalse(config.isAnyCloudConnected())
    }

    @Test
    fun linkedDeviceClient_validatesBackendUrlAndAuthTokenBeforeNetworkCall() = runTest {
        val client = WhatsAppCloudClient()

        val badUrl = client.requestLinkedDevicePairing(
            backendUrl = "",
            idToken = "token123",
            phoneNumber = "967771234567"
        )
        assertFalse(badUrl.success)

        val missingToken = client.requestLinkedDevicePairing(
            backendUrl = "https://example.run.app",
            idToken = "",
            phoneNumber = "967771234567"
        )
        assertFalse(missingToken.success)

        val shortRecipient = client.sendLinkedDeviceText(
            backendUrl = "https://example.run.app",
            idToken = "token123",
            recipientPhone = "123",
            text = "مرحبا"
        )
        assertFalse(shortRecipient.success)
    }
}
