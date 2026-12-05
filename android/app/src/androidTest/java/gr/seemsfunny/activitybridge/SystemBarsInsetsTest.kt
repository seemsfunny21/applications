package gr.seemsfunny.activitybridge

import android.content.pm.ActivityInfo
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ScrollView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class SystemBarsInsetsTest {
    private fun findWebView(view: View): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findWebView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun findScrollView(view: View): ScrollView? {
        if (view is ScrollView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findScrollView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun assertHomeSafeArea(activity: HomeActivity) {
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        assertTrue("Activity content must have a root view", content.childCount > 0)
        val root = content.getChildAt(0)
        val web = findWebView(root)
        assertNotNull("HomeActivity must contain its WebView", web)
        web!!
        assertTrue("Root must be laid out", root.isLaidOut)
        assertTrue("WebView must be laid out", web.isLaidOut)

        val insets = ViewCompat.getRootWindowInsets(root)
        assertNotNull("Window insets must reach the app root", insets)
        val safe = insets!!.getInsets(
            WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout()
        )
        val params = web.layoutParams as FrameLayout.LayoutParams
        assertTrue("Left safe inset must be applied", params.leftMargin >= safe.left)
        assertTrue("Top safe inset must be applied", params.topMargin >= safe.top)
        assertTrue("Right safe inset must be applied", params.rightMargin >= safe.right)
        assertTrue("Bottom safe inset must be applied", params.bottomMargin >= safe.bottom)

        val rootLocation = IntArray(2)
        val webLocation = IntArray(2)
        root.getLocationInWindow(rootLocation)
        web.getLocationInWindow(webLocation)
        assertTrue(
            "WebView must start below the status bar",
            webLocation[1] >= rootLocation[1] + safe.top
        )
        assertTrue(
            "WebView must end above Android navigation controls",
            webLocation[1] + web.height <= rootLocation[1] + root.height - safe.bottom
        )
    }

    @Test
    fun homeWebViewStaysInsideSafeAreaWithCurrentNavigationMode() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scenario = ActivityScenario.launch(HomeActivity::class.java)
        try {
            instrumentation.waitForIdleSync()
            Thread.sleep(700)
            instrumentation.waitForIdleSync()
            scenario.onActivity { assertHomeSafeArea(it) }
        } finally {
            scenario.close()
        }
    }

    @Test
    fun homeWebViewStaysInsideSafeAreaAfterRotation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scenario = ActivityScenario.launch(HomeActivity::class.java)
        try {
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            Thread.sleep(900)
            instrumentation.waitForIdleSync()
            scenario.onActivity { assertHomeSafeArea(it) }
        } finally {
            scenario.close()
        }
    }

    @Test
    fun nativeDashboardBridgePersistsAndClearsImportedRecords() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scenario = ActivityScenario.launch(DashboardActivity::class.java)
        try {
            instrumentation.waitForIdleSync()
            Thread.sleep(700)
            instrumentation.waitForIdleSync()
            val result = AtomicReference<String>()
            val completed = CountDownLatch(1)
            scenario.onActivity { activity ->
                val content = activity.findViewById<ViewGroup>(android.R.id.content)
                val web = findWebView(content)
                assertNotNull("Native dashboard must contain its WebView", web)
                web!!.evaluateJavascript(
                    """(function(){
                        if(typeof window.loadNativeSnapshot!=="function")return "missing-loader";
                        if(typeof NativeActivity==="undefined")return "missing-bridge";
                        var record={source:"Instrumentation test",type:"steps",
                          start:"2026-12-05T00:00:00.000Z",end:"2026-12-05T00:00:00.000Z",
                          value:5,id:"instrumentation:test"};
                        var saved=JSON.parse(NativeActivity.saveSnapshot(JSON.stringify({version:1,records:[record]})));
                        if(!saved.ok)return "save-failed";
                        var count=JSON.parse(saved.snapshot).records.length;
                        var cleared=JSON.parse(NativeActivity.clearSnapshot());
                        if(!cleared.ok)return "clear-failed";
                        return "saved:"+count+",cleared:"+JSON.parse(cleared.snapshot).records.length;
                    })()""",
                    { value -> result.set(value); completed.countDown() }
                )
            }
            assertTrue("Native dashboard bridge did not respond", completed.await(15, TimeUnit.SECONDS))
            assertEquals("\"saved:1,cleared:0\"", result.get())
        } finally {
            scenario.close()
        }
    }

    @Test
    fun activitySettingsScrollViewKeepsItsContentAboveSystemBars() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scenario = ActivityScenario.launch(ActivitySettingsActivity::class.java)
        try {
            instrumentation.waitForIdleSync()
            Thread.sleep(500)
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                val content = activity.findViewById<ViewGroup>(android.R.id.content)
                val scroll = findScrollView(content)
                assertNotNull("Activity settings must contain a ScrollView", scroll)
                scroll!!
                val insets = ViewCompat.getRootWindowInsets(scroll)
                assertNotNull("Window insets must reach Activity settings", insets)
                val safe = insets!!.getInsets(
                    WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.displayCutout()
                )
                assertTrue("Settings content must clear the status bar", scroll.paddingTop >= safe.top)
                assertTrue("Settings content must clear navigation controls", scroll.paddingBottom >= safe.bottom)
            }
        } finally {
            scenario.close()
        }
    }
}
