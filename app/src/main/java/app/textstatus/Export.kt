package app.textstatus

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Export {
    fun render(ctx: Context, d: Design, scale: Float = 1f): Bitmap {
        val bmp = Bitmap.createBitmap((Renderer.W * scale).toInt(), (Renderer.H * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        Renderer.draw(c, ctx, d)
        return bmp
    }

    private fun name() = "TextStatus_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"

    /** Saves to Pictures/Text Status. Android 10+ uses MediaStore (no permission); 8 and 9 write the public folder. */
    fun saveToGallery(ctx: Context, bmp: Bitmap): Boolean = try {
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name())
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Text Status")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val res = ctx.contentResolver
            val uri = res.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)!!
            res.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            cv.clear(); cv.put(MediaStore.Images.Media.IS_PENDING, 0)
            res.update(uri, cv, null, null)
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Text Status")
            dir.mkdirs()
            val f = File(dir, name())
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath), arrayOf("image/png"), null)
        }
        true
    } catch (e: Exception) { false }

    fun shareIntent(ctx: Context, bmp: Bitmap): Intent? = try {
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, name())
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri: Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, ctx.getString(R.string.share_title)
        )
    } catch (e: Exception) { null }
}
