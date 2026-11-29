package dev.rickd.gnotes.online

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class LiveHttpsProbeTest {
    @Test fun platformTlsReachesProductionApiWithoutSendingCredentials() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("checkProduction") == "true")
        val response = HttpsTransport().request("GET", "/api/mobile/v1/session", null, null, null)
        assertEquals(401, response.status)
        val body = MobileProtocol.objectFrom(response.body)
        assertEquals("authentication_required", body.getValue("error").jsonObject.getValue("code").jsonPrimitive.content)
    }
}
