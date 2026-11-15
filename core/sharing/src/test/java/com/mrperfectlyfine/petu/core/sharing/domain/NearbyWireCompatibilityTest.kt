package com.mrperfectlyfine.petu.core.sharing.domain

import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import org.junit.Assert.*
import org.junit.Test

class NearbyWireCompatibilityTest {
    private val profile = NearbyProfile("sender", "Alice", publicKey = "pin")

    @Test fun splitRequestAndReplyKeepTheLegacyV3SerializedFieldsAndDefaults() {
        assertEquals(
            """{"protocolVersion":3,"type":"split","sender":{"deviceId":"sender","name":"Alice","photoBase64":null,"publicKey":"pin"},"transferId":"transfer","nonceBase64":"nonce","payloadBase64":"payload"}""",
            nearbyJson.encodeToString(NearbyRequest.serializer(), NearbyRequest(
                type = "split", sender = profile, transferId = "transfer", nonceBase64 = "nonce", payloadBase64 = "payload",
            )),
        )
        assertEquals(
            """{"protocolVersion":3,"ok":true,"profile":{"deviceId":"sender","name":"Alice","photoBase64":null,"publicKey":"pin"},"transferId":"transfer","digest":"digest","proof":"proof","waitingForApproval":false}""",
            nearbyJson.encodeToString(NearbyReply.serializer(), NearbyReply(
                ok = true, profile = profile, transferId = "transfer", digest = "digest", proof = "proof",
            )),
        )
    }

    @Test fun splitAuthenticationContextIsPreservedAndNewDomainsAreBoundToTheirType() {
        assertEquals("petu-split-v3|sender|recipient|transfer", payloadAad("split", "sender", "recipient", "transfer"))
        assertEquals("petu-ack-v3|transfer|digest", ackValue("split", "transfer", "digest"))
        assertNotEquals(payloadAad("split", "sender", "recipient", "transfer"), payloadAad("period", "sender", "recipient", "transfer"))
        assertNotEquals(payloadAad("period", "sender", "recipient", "transfer"), payloadAad("other", "sender", "recipient", "transfer"))
        assertNotEquals(ackValue("period", "transfer", "digest"), ackValue("other", "transfer", "digest"))
    }
}
