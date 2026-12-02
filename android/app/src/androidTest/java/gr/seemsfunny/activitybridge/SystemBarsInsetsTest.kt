package gr.seemsfunny.activitybridge

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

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

    @Test
    fun homeWebViewStaysInsideSystemBarSafeArea() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scenario = ActivityScenario.launch(HomeActivity::class.java)
        try {
            instrumentation.waitForIdleSync()
            Thread.sleep(700)
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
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
                assertTrue(
                    "WebView must end above Android navigation controls: bottom=${web.bottom}, root=${root.height}, inset=${safe.bottom}",
                    web.bottom <= root.height - safe.bottom + 1
                )
                assertTrue(
                    "WebView must start below the status bar: top=${web.top}, inset=${safe.top}",
                    web.top >= safe.top
                )
            }
        } finally {
            scenario.close()
        }
    }
}
