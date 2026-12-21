package com.gukashare.pajlog.shell

import com.gukashare.pajlog.IPajLogService
import java.io.File
import java.io.RandomAccessFile

/**
 * 运行在 Shizuku UserService 进程里的实现。
 *
 * Shizuku 通过 app_process 把本类加载进一个 uid=2000（ADB shell）的进程，
 * 因此这里的 [File] 以 shell 身份访问 /storage/emulated/0/Android/data/...。
 * 这个进程没有 Android 应用的存储沙箱，但也没有 root 权限：只能读 shell 能读的东西。
 *
 * 只读：这里不提供任何写、删除或执行命令的方法。
 */
class PajLogService : IPajLogService.Stub() {

    override fun destroy() {
        System.exit(0)
    }

    override fun ping(): String {
        val uid = android.os.Process.myUid()
        val pid = android.os.Process.myPid()
        return "uid=$uid pid=$pid"
    }

    override fun listDir(dir: String): Array<String> {
        val f = File(dir)
        if (!f.exists()) return arrayOf("!ERR|not found")
        if (!f.isDirectory) return arrayOf("!ERR|not a directory")
        val entries = f.listFiles() ?: return arrayOf("!ERR|cannot list directory")
        return entries.map { e ->
            val kind = if (e.isDirectory) "D" else "F"
            "$kind|${e.name}|${e.length()}|${e.lastModified()}"
        }.toTypedArray()
    }

    override fun findLogDirs(root: String): Array<String> {
        val rootFile = File(root)
        if (!rootFile.isDirectory) return emptyArray()
        val out = ArrayList<String>()
        val visited = HashSet<String>()
        var visitedCount = 0
        fun walk(dir: File, depth: Int) {
            if (depth > 6 || visitedCount > 4000 || out.size >= 8) return
            val canon = try {
                dir.canonicalPath
            } catch (_: Throwable) {
                dir.absolutePath
            }
            if (!visited.add(canon)) return
            visitedCount++
            val children = try {
                dir.listFiles()
            } catch (_: Throwable) {
                null
            } ?: return
            val hasLog = children.any {
                it.isFile && it.name.startsWith("log", ignoreCase = true) && it.name.endsWith(".txt", ignoreCase = true)
            }
            if (hasLog) {
                out.add(dir.absolutePath)
                return
            }
            for (c in children) {
                if (!c.isDirectory) continue
                if (c.name == "cache" || c.name == "code_cache" || c.name.startsWith(".")) continue
                walk(c, depth + 1)
            }
        }
        try {
            walk(rootFile, 0)
        } catch (_: Throwable) {
        }
        return out.toTypedArray()
    }

    override fun fileSize(path: String): Long {
        val f = File(path)
        return if (f.isFile) f.length() else -1L
    }

    override fun readChunk(path: String, offset: Long, length: Int): ByteArray {
        val want = length.coerceIn(1, 512 * 1024)
        RandomAccessFile(path, "r").use { raf ->
            if (offset >= raf.length()) return ByteArray(0)
            val size = minOf(want.toLong(), raf.length() - offset).toInt()
            val buf = ByteArray(size)
            raf.seek(offset)
            var read = 0
            while (read < size) {
                val n = raf.read(buf, read, size - read)
                if (n <= 0) break
                read += n
            }
            return if (read == size) buf else buf.copyOf(read)
        }
    }
}
