package com.gukashare.pajlog;

// 运行在 Shizuku UserService 进程（shell 身份，uid 2000）里的只读文件服务。
// 只暴露列目录与分块读文件两个能力，不提供写/删/执行命令。
// 注：AIDL 要求「要么全部方法带 id，要么全部不带」——这里统一带 id；
// destroy=16777114 是 Shizuku 约定的销毁事务号。
interface IPajLogService {

    void destroy() = 16777114;

    String ping() = 1;

    // 每个元素："D|name|size|mtime" 或 "F|name|size|mtime"；出错时返回 ["!ERR|message"]
    String[] listDir(String dir) = 2;

    // 从 offset 开始最多读 length 字节；到 EOF 返回空数组。单次最多 512KB，避免 Binder 事务超限。
    byte[] readChunk(String path, long offset, int length) = 3;

    // 文件字节数（用于赛前悬浮窗轮询 tail）；不存在返回 -1
    long fileSize(String path) = 4;

    // 在 root 下递归查找含 log*.txt 的日志目录（只读列目录，最多 6 层/4000 项/8 个结果）
    String[] findLogDirs(String root) = 5;
}
