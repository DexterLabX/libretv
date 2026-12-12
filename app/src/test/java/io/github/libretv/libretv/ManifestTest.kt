package io.github.libretv.libretv

import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ManifestTest {

    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test
    fun launcherHasLeanbackAndBanner() {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            .setPackage(context.packageName)
        val resolved = context.packageManager.queryIntentActivities(intent, 0)
        // One launcher entry: the real activity itself, no alias.
        assertEquals(LibreTVActivity::class.java.name, resolved.single().activityInfo.name)
        org.junit.Assert.assertTrue(resolved.single().activityInfo.targetActivity.isNullOrEmpty())

        val appInfo = context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        assertNotEquals("application banner must be set for TV launchers", 0, appInfo.banner)
    }

    @Test
    fun leanbackIsRequiredAndTouchscreenOptional() {
        val pkg = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_CONFIGURATIONS)
        val features = assertNotNull(pkg.reqFeatures).let { pkg.reqFeatures!!.associateBy { it.name } }
        val leanback = features.getValue("android.software.leanback")
        val touch = features.getValue("android.hardware.touchscreen")
        assertNotEquals(0, leanback.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED)
        assertEquals(0, touch.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED)
    }
}
