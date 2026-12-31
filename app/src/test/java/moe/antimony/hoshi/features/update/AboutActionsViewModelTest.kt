package moe.antimony.hoshi.features.update

import java.io.IOException
import moe.antimony.hoshi.R
import moe.antimony.hoshi.ui.ErrorDiagnosticEvents
import moe.antimony.hoshi.ui.resolve
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutActionsViewModelTest {
    @Test fun linkFailureReachesVisibleStateAndHistory() {
        ErrorDiagnosticEvents.buffer.drain()
        val model = AboutActionsViewModel()
        val linkError = IOException("No browser", IOException("No matching activity"))
        model.reportError(R.string.about_open_link_failed, linkError)
        assertTrue(model.state.value.error!!.resolve({ _, _ -> "Failed" }, { _, _, _ -> "" }).contains("No matching activity"))
        assertSame(linkError, ErrorDiagnosticEvents.buffer.drain().single().error)
        model.dismissError()
        assertNull(model.state.value.error)
    }
}
