package com.hippo.unifile

import android.net.Uri
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.FileInputStream
import java.io.FileOutputStream

abstract class UniFile {
    abstract val name: String?
    abstract val filePath: String?
    abstract val uri: Uri

    abstract val isDirectory: Boolean
    abstract val isFile: Boolean

    abstract fun exists(): Boolean
    val exists: Boolean get() = exists()

    abstract fun createDirectory(displayName: String): UniFile?
    abstract fun createFile(displayName: String): UniFile?
    abstract fun openInputStream(): InputStream
    abstract fun openOutputStream(): OutputStream
    abstract fun delete(): Boolean
    abstract fun listFiles(): Array<UniFile>?
    abstract fun findFile(displayName: String): UniFile?
    abstract fun length(): Long
    abstract fun lastModified(): Long

    companion object {
        fun fromFile(file: File): UniFile? {
            return RawFile(file)
        }
        fun fromUri(context: Any?, uri: Uri): UniFile? {
            val path = uri.toString()
            return fromFile(File(path))
        }
    }
}

class RawFile(private val file: File) : UniFile() {
    override val name: String?
        get() = file.name
    override val filePath: String?
        get() = file.absolutePath
    override val uri: Uri
        get() = Uri.parse(file.absolutePath)

    override val isDirectory: Boolean
        get() = file.isDirectory
    override val isFile: Boolean
        get() = file.isFile

    override fun exists(): Boolean = file.exists()
    override fun createDirectory(displayName: String): UniFile? {
        val dir = File(file, displayName)
        if (!dir.exists()) dir.mkdirs()
        return RawFile(dir)
    }
    override fun createFile(displayName: String): UniFile? {
        val newFile = File(file, displayName)
        if (!newFile.exists()) newFile.createNewFile()
        return RawFile(newFile)
    }
    override fun openInputStream(): InputStream = FileInputStream(file)
    override fun openOutputStream(): OutputStream = FileOutputStream(file)
    override fun delete(): Boolean = file.delete()
    override fun listFiles(): Array<UniFile>? {
        return file.listFiles()?.map { RawFile(it) }?.toTypedArray()
    }
    override fun findFile(displayName: String): UniFile? {
        val target = File(file, displayName)
        return if (target.exists()) RawFile(target) else null
    }
    override fun length(): Long = file.length()
    override fun lastModified(): Long = file.lastModified()
}
