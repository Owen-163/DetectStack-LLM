package com.detectstack.llm.feature.detection

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.detectstack.llm.core.data.model.DetectorSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class DetectorSettingsTest {
    @Test fun localChoiceIsReadBackAndLegacyChoicesAreRespected() {
        val original = InstrumentationRegistry.getInstrumentation().targetContext
        val suffix = UUID.randomUUID().toString()
        val context = object : ContextWrapper(original) {
            override fun getSharedPreferences(name: String, mode: Int) =
                original.getSharedPreferences("$name-$suffix", mode)
        }
        try {
            assertEquals(DetectorSettings.REMOTE, DetectorSettings.get(context))
            context.getSharedPreferences("model_settings", Context.MODE_PRIVATE)
                .edit().putString("detection_model", DetectorSettings.LOCAL).apply()
            assertEquals(DetectorSettings.LOCAL, DetectorSettings.get(context))
            DetectorSettings.set(context, DetectorSettings.REMOTE)
            assertEquals(DetectorSettings.REMOTE, DetectorSettings.get(context))
            DetectorSettings.set(context, DetectorSettings.LOCAL)
            assertEquals(DetectorSettings.LOCAL, DetectorSettings.get(context))
        } finally {
            original.deleteSharedPreferences("profile_settings-$suffix")
            original.deleteSharedPreferences("model_settings-$suffix")
        }
    }
}
