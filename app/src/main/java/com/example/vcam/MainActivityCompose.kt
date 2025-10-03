package com.example.vcam

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.*

class MainActivityCompose : ComponentActivity(), TextureView.SurfaceTextureListener {

    private var mediaPlayer: MediaPlayer? = null
    private val videoList = mutableListOf<VideoItem>()
    private val appList = mutableListOf<AppItem>()
    private var textureView: TextureView? = null
    
    // Currently selected items
    private var selectedVideo: VideoItem? = null
    private var selectedApp: AppItem? = null

    private companion object {
        const val STORAGE_PERMISSION_CODE = 100
    }

    // Data classes
    data class VideoItem(val name: String, val path: String)
    data class AppItem(val appName: String, val packageName: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        checkPermissions()
        loadInstalledApps()
        
        setContent {
            VirtualCameraTheme {
                VirtualCameraApp(
                    videoList = videoList,
                    appList = appList,
                    onVideoSelected = { video ->
                        selectedVideo = video
                        if (video != null) {
                            playVideo(video.path)
                            if (selectedApp != null && selectedApp!!.packageName.isNotEmpty()) {
                                copyVideoToPackageDirectory()
                            }
                        } else {
                            releaseMediaPlayer()
                        }
                    },
                    onAppSelected = { app ->
                        selectedApp = app
                        if (app != null && app.packageName.isNotEmpty()) {
                            Toast.makeText(this@MainActivityCompose, "Selected: ${app.packageName}", Toast.LENGTH_SHORT).show()
                            if (selectedVideo != null && selectedVideo!!.path.isNotEmpty()) {
                                copyVideoToPackageDirectory()
                            }
                        }
                    },
                    surfaceTextureListener = this
                )
            }
        }
    }

    @Composable
    fun VirtualCameraTheme(content: @Composable () -> Unit) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = Color(0xFF4CAF50),
                background = Color.Black,
                surface = Color(0xFF1E1E1E)
            ),
            content = content
        )
    }

    @Composable
    fun VirtualCameraApp(
        videoList: List<VideoItem>,
        appList: List<AppItem>,
        onVideoSelected: (VideoItem?) -> Unit,
        onAppSelected: (AppItem?) -> Unit,
        surfaceTextureListener: TextureView.SurfaceTextureListener
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // Top controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .background(
                        Color.Black.copy(alpha = 0.8f),
                        shape = MaterialTheme.shapes.medium
                    )
                    .padding(16.dp)
            ) {
                Text(
                    text = "Select Video from Storage",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                )

                // Video Spinner
                VideoDropdown(
                    videoList = videoList,
                    onVideoSelected = onVideoSelected,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                )

                // App Spinner
                AppDropdown(
                    appList = appList,
                    onAppSelected = onAppSelected,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Video preview with 1:1 aspect ratio, centered
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { context ->
                        TextureView(context).apply {
                            setSurfaceTextureListener(surfaceTextureListener)
                            Log.d("VCAM", "TextureView created")
                        }
                    },
                    update = { view ->
                        textureView = view
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f) // Force 1:1 aspect ratio
                        .background(Color.Gray) // Temporary background to see the area
                )
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun VideoDropdown(
        videoList: List<VideoItem>,
        onVideoSelected: (VideoItem?) -> Unit,
        modifier: Modifier = Modifier
    ) {
        var expanded by remember { mutableStateOf(false) }
        var selectedText by remember { mutableStateOf("Select a video") }

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
            modifier = modifier
        ) {
            OutlinedTextField(
                value = selectedText,
                onValueChange = {},
                readOnly = true,
                label = { Text("Video") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedLabelColor = Color.White,
                    unfocusedLabelColor = Color.Gray
                ),
                modifier = Modifier.menuAnchor()
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Select a video") },
                    onClick = {
                        selectedText = "Select a video"
                        onVideoSelected(null)
                        expanded = false
                    }
                )
                videoList.forEach { video ->
                    DropdownMenuItem(
                        text = { Text(video.name) },
                        onClick = {
                            selectedText = video.name
                            onVideoSelected(video)
                            expanded = false
                        }
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun AppDropdown(
        appList: List<AppItem>,
        onAppSelected: (AppItem?) -> Unit,
        modifier: Modifier = Modifier
    ) {
        var expanded by remember { mutableStateOf(false) }
        var selectedText by remember { mutableStateOf("Select an app") }

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
            modifier = modifier
        ) {
            OutlinedTextField(
                value = selectedText,
                onValueChange = {},
                readOnly = true,
                label = { Text("App") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedLabelColor = Color.White,
                    unfocusedLabelColor = Color.Gray
                ),
                modifier = Modifier.menuAnchor()
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Select an app") },
                    onClick = {
                        selectedText = "Select an app"
                        onAppSelected(null)
                        expanded = false
                    }
                )
                appList.forEach { app ->
                    DropdownMenuItem(
                        text = { Text("${app.appName} (${app.packageName})") },
                        onClick = {
                            selectedText = "${app.appName} (${app.packageName})"
                            onAppSelected(app)
                            expanded = false
                        }
                    )
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        releaseMediaPlayer()
    }

    override fun onDestroy() {
        super.onDestroy()
        releaseMediaPlayer()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty()) {
            if (grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadVideosFromStorage()
            } else {
                Toast.makeText(this, "Storage permission is required to access videos", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun checkPermissions() {
        if (!hasPermission()) {
            requestPermission()
        } else {
            loadVideosFromStorage()
        }
    }

    private fun loadVideosFromStorage() {
        videoList.clear()
        Log.d("VCAM", "Starting to load videos from storage...")

        try {
            val projection = arrayOf(
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media._ID
            )

            val selection = "${MediaStore.Video.Media.SIZE} > ? AND ${MediaStore.Video.Media.DURATION} > ?"
            val selectionArgs = arrayOf("1024", "1000")

            Log.d("VCAM", "Querying MediaStore...")
            val cursor: Cursor? = contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Video.Media.DISPLAY_NAME} ASC"
            )

            Log.d("VCAM", "Cursor obtained: ${cursor != null}")
            cursor?.use {
                Log.d("VCAM", "Cursor count: ${it.count}")
                var videoCount = 0
                while (it.moveToNext()) {
                    try {
                        val name = it.getString(it.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME))
                        val path = it.getString(it.getColumnIndexOrThrow(MediaStore.Video.Media.DATA))
                        val size = it.getLong(it.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE))
                        val duration = it.getLong(it.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION))
                        
                        Log.d("VCAM", "Found video: $name, path: $path, size: $size, duration: $duration")
                        
                        val file = File(path)
                        if (file.exists() && file.canRead() && size > 0) {
                            videoList.add(VideoItem(name, path))
                            videoCount++
                            Log.d("VCAM", "Added video: $name")
                        } else {
                            Log.w("VCAM", "Video file not accessible: $path")
                        }
                    } catch (e: Exception) {
                        Log.e("VCAM", "Error processing video entry", e)
                    }
                }
                Log.d("VCAM", "Total videos loaded: $videoCount")
            }
        } catch (e: Exception) {
            Log.e("VCAM", "Error loading videos from storage", e)
            Toast.makeText(this, "Error accessing videos: ${e.message}", Toast.LENGTH_LONG).show()
        }

        if (videoList.isEmpty()) {
            Log.w("VCAM", "No videos found using MediaStore, trying alternative method...")
            loadVideosFromCommonDirectories()
        } else {
            Log.d("VCAM", "Successfully loaded ${videoList.size} videos")
            Toast.makeText(this, "Found ${videoList.size} videos", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadVideosFromCommonDirectories() {
        Log.d("VCAM", "Scanning common video directories...")
        
        val commonVideoDirs = listOf(
            "${Environment.getExternalStorageDirectory()}/DCIM/Camera",
            "${Environment.getExternalStorageDirectory()}/Movies",
            "${Environment.getExternalStorageDirectory()}/Download"
        )
        
        val videoExtensions = listOf(".mp4", ".avi", ".mkv", ".mov", ".3gp", ".webm")
        
        for (dirPath in commonVideoDirs) {
            val dir = File(dirPath)
            if (dir.exists() && dir.isDirectory && dir.canRead()) {
                Log.d("VCAM", "Scanning directory: $dirPath")
                try {
                    dir.listFiles()?.forEach { file ->
                        if (file.isFile && file.canRead()) {
                            val extension = file.extension.lowercase()
                            if (videoExtensions.any { it.substring(1) == extension }) {
                                if (file.length() > 1024) {
                                    videoList.add(VideoItem(file.name, file.absolutePath))
                                    Log.d("VCAM", "Found video file: ${file.name}")
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w("VCAM", "Cannot access directory: $dirPath", e)
                }
            }
        }
        
        if (videoList.isEmpty()) {
            Toast.makeText(this, "No videos found in storage", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "Found ${videoList.size} videos", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadInstalledApps() {
        appList.clear()
        Log.d("VCAM", "Starting to load installed camera apps...")

        try {
            val packageManager = packageManager
            val packageInfoList = packageManager.getInstalledPackages(PackageManager.GET_META_DATA)
            
            Log.d("VCAM", "Total installed packages: ${packageInfoList.size}")

            for (packageInfo in packageInfoList) {
                val packageName = packageInfo.packageName
                val appInfo = packageInfo.applicationInfo
                
                if (isCameraApp(packageName, appInfo)) {
                    val appName = packageManager.getApplicationLabel(appInfo).toString()
                    appList.add(AppItem(appName, packageName))
                    Log.d("VCAM", "Found camera app: $appName ($packageName)")
                }
            }

            appList.sortBy { it.appName.lowercase() }

        } catch (e: Exception) {
            e.printStackTrace()
            Log.e("VCAM", "Failed to load apps", e)
            Toast.makeText(this, "Failed to load apps: ${e.message}", Toast.LENGTH_SHORT).show()
        }

        if (appList.isEmpty()) {
            Toast.makeText(this, "No camera apps found. Install TikTok, Instagram, WhatsApp, etc.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "Found ${appList.size} camera apps", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isCameraApp(packageName: String, appInfo: ApplicationInfo): Boolean {
        // Popular camera apps
        val cameraApps = arrayOf(
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.instagram.android",
            "com.facebook.katana", "com.facebook.orca", "com.snapchat.android",
            "org.telegram.messenger", "com.whatsapp", "com.whatsapp.w4b",
            "com.discord", "com.viber.voip", "com.skype.raider",
            "us.zoom.videomeetings", "com.microsoft.teams", "com.google.android.apps.tachyon",
            "com.google.android.youtube", "com.twitter.android", "com.linkedin.android",
            "com.vsco.cam", "com.lightricks.facetune.free", "com.niksoftware.snapseed",
            "com.adobe.lrmobile", "com.canva.editor", "com.picsart.studio",
            "com.tinder", "com.bumble.app", "com.badoo.mobile"
        )
        
        // Check exact matches
        if (cameraApps.contains(packageName)) {
            return true
        }
        
        // Check keywords for user apps
        val isUserApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0
        if (isUserApp) {
            val keywords = arrayOf("camera", "cam", "photo", "video", "snap", "pic")
            val lowerPackageName = packageName.lowercase()
            return keywords.any { lowerPackageName.contains(it) }
        }
        
        return false
    }

    private fun copyVideoToPackageDirectory() {
        if (selectedVideo == null || selectedApp == null || 
            selectedVideo!!.path.isEmpty() || selectedApp!!.packageName.isEmpty()) {
            return
        }

        try {
            val packageDir = "${Environment.getExternalStorageDirectory().absolutePath}/${selectedApp!!.packageName}/files/Camera1/"
            val packageDirFile = File(packageDir)
            
            if (!packageDirFile.exists()) {
                packageDirFile.mkdirs()
            }

            val sourceFile = File(selectedVideo!!.path)
            val destFile = File(packageDir + "virtual.mp4")

            if (destFile.exists()) {
                destFile.delete()
            }

            if (sourceFile.exists()) {
                copyFile(sourceFile, destFile)
                Toast.makeText(this, "Video copied to ${selectedApp!!.appName}", Toast.LENGTH_LONG).show()
                Log.d("VCAM", "Video copied to: ${destFile.absolutePath}")
            }

        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Failed to copy video: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyFile(source: File, dest: File) {
        FileInputStream(source).use { fis ->
            FileOutputStream(dest).use { fos ->
                val buffer = ByteArray(8192)
                var len: Int
                while (fis.read(buffer).also { len = it } > 0) {
                    fos.write(buffer, 0, len)
                }
                fos.flush()
            }
        }
    }

    private fun playVideo(videoPath: String) {
        try {
            releaseMediaPlayer()
            
            Log.d("VCAM", "Playing video: $videoPath")
            
            mediaPlayer = MediaPlayer().apply {
                reset()
                setDataSource(videoPath)
                isLooping = true
                
                // Set surface if available
                textureView?.let { tv ->
                    if (tv.isAvailable) {
                        setSurface(Surface(tv.surfaceTexture))
                        Log.d("VCAM", "Surface set to MediaPlayer")
                    }
                }
                
                setOnPreparedListener { mp ->
                    Log.d("VCAM", "Video prepared, starting playback")
                    mp.start()
                }
                
                setOnErrorListener { _, what, extra ->
                    Log.e("VCAM", "MediaPlayer error: what=$what, extra=$extra")
                    Toast.makeText(this@MainActivityCompose, "Error playing video", Toast.LENGTH_SHORT).show()
                    releaseMediaPlayer()
                    true
                }
                
                prepareAsync()
            }
            
        } catch (e: Exception) {
            e.printStackTrace()
            Log.e("VCAM", "Failed to play video: $videoPath", e)
            Toast.makeText(this, "Failed to play video: ${e.message}", Toast.LENGTH_SHORT).show()
            releaseMediaPlayer()
        }
    }

    private fun releaseMediaPlayer() {
        mediaPlayer?.let { player ->
            try {
                if (player.isPlaying) {
                    player.stop()
                }
                player.reset()
                player.release()
                Log.d("VCAM", "MediaPlayer released")
            } catch (e: Exception) {
                Log.e("VCAM", "Error releasing MediaPlayer", e)
            } finally {
                mediaPlayer = null
            }
        }
    }

    // TextureView.SurfaceTextureListener methods
    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        Log.d("VCAM", "Surface available: ${width}x${height}")
        
        val size = minOf(width, height)
        surface.setDefaultBufferSize(size, size)
        
        mediaPlayer?.let { player ->
            player.setSurface(Surface(surface))
            Log.d("VCAM", "Surface set to existing MediaPlayer")
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        Log.d("VCAM", "Surface size changed: ${width}x${height}")
        val size = minOf(width, height)
        surface.setDefaultBufferSize(size, size)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        releaseMediaPlayer()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        // Called when surface texture is updated
    }

    private fun requestPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val permissions = mutableListOf<String>()
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_DENIED) {
                    permissions.add(Manifest.permission.READ_MEDIA_VIDEO)
                }
            } else {
                if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_DENIED) {
                    permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
            }
            
            if (permissions.isNotEmpty()) {
                AlertDialog.Builder(this).apply {
                    setTitle("Permission Required")
                    setMessage("Storage permission is required to access videos from your device.")
                    setNegativeButton("Cancel") { _, _ ->
                        Toast.makeText(this@MainActivityCompose, "Storage permission is required", Toast.LENGTH_LONG).show()
                    }
                    setPositiveButton("Grant") { _, _ ->
                        requestPermissions(permissions.toTypedArray(), STORAGE_PERMISSION_CODE)
                    }
                    show()
                }
            }
        }
    }

    private fun hasPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}