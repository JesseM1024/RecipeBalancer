package com.jessetech.recipebalancer.core.io;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * 安全的 properties 读取：畸形内容（如损坏的 Unicode 转义）不会抛出异常。
 *
 * <p>{@link Properties#load(Reader)} 遇到坏转义抛的是 {@link IllegalArgumentException}
 * 而不是 {@link IOException}；若发生在静态初始化块里会变成 {@code ExceptionInInitializerError}，
 * 导致整个界面类后续永久不可用。这里统一捕获并把错误返回给调用方处理。
 */
public final class PropertiesFile {

    /** 读取结果；{@code error == null} 表示成功，失败时 {@code properties} 为空表。 */
    public static final class Result {
        private final Properties properties;
        private final Exception error;

        Result(Properties properties, Exception error) {
            this.properties = properties;
            this.error = error;
        }

        public Properties properties() {
            return properties;
        }

        public Exception error() {
            return error;
        }
    }

    private PropertiesFile() {
    }

    public static Result load(Path path) {
        Properties properties = new Properties();
        if (!Files.isRegularFile(path)) {
            return new Result(properties, null);
        }
        try (Reader reader = Files.newBufferedReader(path)) {
            properties.load(reader);
            return new Result(properties, null);
        } catch (IOException | RuntimeException e) {
            return new Result(new Properties(), e);
        }
    }
}
