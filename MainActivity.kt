package com.ashiq.scanner

import android.app.Activity
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.widget.*
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot

class MainActivity : Activity() {
    private lateinit var preview: ImageView
    private lateinit var count: TextView
    private lateinit var ocrText: EditText
    private val pages = mutableListOf<Bitmap>()
    private var current: Bitmap? = null
    private var cameraFile: File? = null
    private val cameraCode = 41
    private val galleryCode = 42

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        preview = findViewById(R.id.preview)
        count = findViewById(R.id.count)
        ocrText = findViewById(R.id.ocrText)
        OpenCVLoader.initDebug()
        findViewById<Button>(R.id.camera).setOnClickListener { takePhoto() }
        findViewById<Button>(R.id.gallery).setOnClickListener { pickImage() }
        findViewById<Button>(R.id.autoCrop).setOnClickListener { autoCrop() }
        findViewById<Button>(R.id.ocr).setOnClickListener { extractText() }
        findViewById<Button>(R.id.addPage).setOnClickListener {
            current?.let { pages.add(it.copy(Bitmap.Config.ARGB_8888, false)); updateCount() }
                ?: toast("Pehle camera ya gallery se page add karein")
        }
        findViewById<Button>(R.id.export).setOnClickListener { exportPdf() }
        findViewById<RadioGroup>(R.id.filters).setOnCheckedChangeListener { _, _ -> current?.let { showFiltered(it) } }
    }

    private fun takePhoto() {
        val f = File(cacheDir, "capture_${System.currentTimeMillis()}.jpg")
        cameraFile = f
        val uri = FileProvider.getUriForFile(this, "$packageName.provider", f)
        val i = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (i.resolveActivity(packageManager) != null) startActivityForResult(i, cameraCode) else toast("Camera app nahi mili")
    }

    private fun pickImage() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE) }
        startActivityForResult(i, galleryCode)
    }

    @Deprecated("Legacy activity result for Android 10 compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        try {
            val bitmap = when (requestCode) {
                cameraCode -> BitmapFactory.decodeFile(cameraFile?.absolutePath)
                galleryCode -> data?.data?.let { contentResolver.openInputStream(it)?.use { stream -> BitmapFactory.decodeStream(stream) } }
                else -> null
            }
            if (bitmap != null) { current = bitmap; showFiltered(bitmap) }
        } catch (e: Exception) { toast("Image open nahi hui: ${e.localizedMessage}") }
    }

    private fun autoCrop() {
        val src = current ?: run { toast("Pehle document select karein"); return }
        if (!OpenCVLoader.initDebug()) { toast("Image processing library load nahi hui"); return }
        try {
            val input = Mat()
            Utils.bitmapToMat(src, input)
            val gray = Mat(); val blurred = Mat(); val edges = Mat()
            Imgproc.cvtColor(input, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
            Imgproc.Canny(blurred, edges, 60.0, 180.0)
            val contours = ArrayList<MatOfPoint>()
            Imgproc.findContours(edges, contours, Mat(), Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
            var best: MatOfPoint2f? = null
            var bestArea = 0.0
            for (contour in contours) {
                val curve = MatOfPoint2f(*contour.toArray())
                val approx = MatOfPoint2f()
                val perimeter = Imgproc.arcLength(curve, true)
                Imgproc.approxPolyDP(curve, approx, 0.02 * perimeter, true)
                val area = kotlin.math.abs(Imgproc.contourArea(MatOfPoint(*approx.toArray())))
                if (approx.total() == 4L && area > bestArea && area > input.rows() * input.cols() * 0.12) {
                    best = approx; bestArea = area
                }
            }
            if (best == null) { toast("Document ke corners detect nahi huay. Behtar roshni mein dobara try karein."); return }
            val points = orderCorners(best!!.toArray())
            val width = maxOf(distance(points[0], points[1]), distance(points[3], points[2])).toInt().coerceAtLeast(1)
            val height = maxOf(distance(points[0], points[3]), distance(points[1], points[2])).toInt().coerceAtLeast(1)
            val srcPts = MatOfPoint2f(*points)
            val dstPts = MatOfPoint2f(Point(0.0, 0.0), Point((width - 1).toDouble(), 0.0), Point((width - 1).toDouble(), (height - 1).toDouble()), Point(0.0, (height - 1).toDouble()))
            val transform = Imgproc.getPerspectiveTransform(srcPts, dstPts)
            val warped = Mat(height, width, CvType.CV_8UC4)
            Imgproc.warpPerspective(input, warped, transform, Size(width.toDouble(), height.toDouble()))
            val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(warped, result)
            current = result
            showFiltered(result)
            toast("Document crop aur straighten ho gaya")
        } catch (e: Exception) { toast("Auto crop nahi ho saka: ${e.localizedMessage}") }
    }

    private fun orderCorners(p: Array<Point>): Array<Point> {
        val tl = p.minBy { it.x + it.y }
        val br = p.maxBy { it.x + it.y }
        val tr = p.maxBy { it.x - it.y }
        val bl = p.minBy { it.x - it.y }
        return arrayOf(tl, tr, br, bl)
    }
    private fun distance(a: Point, b: Point) = hypot(a.x - b.x, a.y - b.y)

    private fun extractText() {
        val bitmap = current ?: run { toast("Pehle document select karein"); return }
        ocrText.setText("Reading text…")
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result -> ocrText.setText(result.text.ifBlank { "No text detected" }) }
            .addOnFailureListener { ocrText.setText(""); toast("Text read nahi ho saka: ${it.localizedMessage}") }
            .addOnCompleteListener { recognizer.close() }
    }

    private fun showFiltered(source: Bitmap) { preview.setImageBitmap(filteredBitmap(source)) }

    private fun filteredBitmap(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (findViewById<RadioGroup>(R.id.filters).checkedRadioButtonId) {
            R.id.gray -> paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            R.id.bw -> {
                val m = ColorMatrix(floatArrayOf(0.30f,0.59f,0.11f,0f,0f, 0.30f,0.59f,0.11f,0f,0f, 0.30f,0.59f,0.11f,0f,0f, 0f,0f,0f,1f,0f))
                paint.colorFilter = ColorMatrixColorFilter(m)
            }
            R.id.color -> {
                val m = ColorMatrix(floatArrayOf(1.25f,0f,0f,0f,-18f, 0f,1.25f,0f,0f,-18f, 0f,0f,1.25f,0f,-18f, 0f,0f,0f,1f,0f))
                paint.colorFilter = ColorMatrixColorFilter(m)
            }
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private fun exportPdf() {
        val all = pages.toMutableList()
        if (all.isEmpty()) current?.let { all.add(it) }
        if (all.isEmpty()) { toast("PDF banane se pehle page scan karein"); return }
        val dpi = if (findViewById<RadioGroup>(R.id.dpi).checkedRadioButtonId == R.id.dpi600) 600 else 300
        val doc = PdfDocument()
        try {
            all.forEachIndexed { index, bitmap ->
                // DPI selection controls raster output dimensions; it cannot add detail absent in the source photo.
                val maxW = if (dpi == 600) 5100 else 2550
                val ratio = minOf(1f, maxW.toFloat() / bitmap.width)
                val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
                val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
                val pageInfo = PdfDocument.PageInfo.Builder(w, h, index + 1).create()
                val page = doc.startPage(pageInfo)
                val filtered = filteredBitmap(bitmap)
                page.canvas.drawBitmap(filtered, null, Rect(0, 0, w, h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                doc.finishPage(page)
            }
            val dir = File(getExternalFilesDir(null), "AshiqScanner").apply { mkdirs() }
            val file = File(dir, "Scan_${System.currentTimeMillis()}_${dpi}dpi.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            toast("PDF saved in app storage: ${file.name}")
            val uri = FileProvider.getUriForFile(this, "$packageName.provider", file)
            val share = Intent(Intent.ACTION_SEND).apply { type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            startActivity(Intent.createChooser(share, "Share PDF"))
        } catch (e: Exception) { toast("PDF export failed: ${e.localizedMessage}") }
        finally { doc.close() }
    }

    private fun updateCount() { count.text = "${pages.size} page(s) added" }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
