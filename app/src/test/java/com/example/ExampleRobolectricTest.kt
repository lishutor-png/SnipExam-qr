package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.SnipExamPayload
import com.example.qr.QrCodeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun appNameAndQrRoundTripVerification() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("SnipExam QR Generator", appName)

    val payload = SnipExamPayload.buildPayload("https://forms.office.com/r/TestExam", "073925")
    val rendered = QrCodeEngine.generateAndVerifyQr(
      payload = payload,
      sizePx = 512,
      logoBitmap = null,
      useLogo = false,
    )
    assertTrue(rendered.verified)
    assertEquals(512, rendered.bitmap.width)
    assertEquals(512, rendered.bitmap.height)
  }
}
