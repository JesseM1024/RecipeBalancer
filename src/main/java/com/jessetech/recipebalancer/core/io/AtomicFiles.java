package com.jessetech.recipebalancer.core.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * 原子写文件：先写同目录临时文件，再原子移动覆盖目标。
 *
 * <p>直接截断目标再写，写到一半崩溃/断电/磁盘满会留下半个文件；这里保证调用方
 * 要么看到旧的完整文件，要么看到新的完整文件（不支持原子移动的文件系统退化为
 * 普通替换）。临时文件后缀刻意不用 {@code .json}，避免被 {@link ScenarioStore#names()}
 * 误当成工作区列出。
 */
public final class AtomicFiles {

    private AtomicFiles() {
    }

    public static void writeString(Path target, String content) throws IOException {
        byte[] bytes = content == null ? new byte[0] : content.getBytes(StandardCharsets.UTF_8);
        write(target, bytes);
    }

    public static void write(Path target, byte[] bytes) throws IOException {
        Path absoluteTarget = target.toAbsolutePath();
        Path parent = absoluteTarget.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = Files.createTempFile(parent, "." + absoluteTarget.getFileName() + "-", ".tmp");
        boolean moved = false;
        try {
            Files.write(temp, bytes);
            move(temp, absoluteTarget);
            moved = true;
        } finally {
            if (!moved) {
                deleteQuietly(temp);
            }
        }
    }

    public static void copy(Path source, Path target) throws IOException {
        Path absoluteTarget = target.toAbsolutePath();
        Path parent = absoluteTarget.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = Files.createTempFile(parent, "." + absoluteTarget.getFileName() + "-", ".tmp");
        boolean moved = false;
        try {
            Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
            move(temp, absoluteTarget);
            moved = true;
        } finally {
            if (!moved) {
                deleteQuietly(temp);
            }
        }
    }

    private static void move(Path temp, Path target) throws IOException {
        try {
            Files.move(temp, target,
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
