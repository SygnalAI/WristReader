package com.sygnalai.wristreader.phone.sync

import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Status
import org.junit.Assert.assertTrue
import org.junit.Test

class DataLayerErrorTest {
    @Test fun apiException_includesStatusCode() {
        val text = describeDataLayerError(ApiException(Status(17, "API_UNAVAILABLE")))
        assertTrue(text, text.contains("17"))
    }

    @Test fun otherException_includesTypeAndMessage() {
        val text = describeDataLayerError(IllegalStateException("boom"))
        assertTrue(text, text.contains("IllegalStateException") && text.contains("boom"))
    }
}
