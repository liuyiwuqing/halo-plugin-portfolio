package site.muyin.portfolio;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 校验插件 JAR 内的控制台资源目录与打包器声明的入口一致。
 *
 * <p>Halo 2.26 起 {@code @halo-dev/ui-plugin-bundler-kit} 会依据 {@code plugin.yaml} 的
 * {@code spec.requires} 选择产物形态：最低版本不低于 2.26 时输出 ESM，并额外写出
 * {@code ui/ui-plugin.json} 声明入口脚本与样式表。若 Gradle 把产物复制到 {@code console}，
 * Halo 2.28 将完全找不到控制台资源。
 */
class UiBundleLayoutTest {

    private static final String UI_PLUGIN_MANIFEST = "ui/ui-plugin.json";
    private static final Pattern ENTRY = Pattern.compile("\"entry\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern STYLE = Pattern.compile("\"style\"\\s*:\\s*\"([^\"]+)\"");

    @Test
    void uiBundleDirectoryMatchesBundlerManifest() throws IOException {
        var pluginJar = Path.of(System.getProperty("portfolio.pluginJar"));
        try (var jar = new JarFile(pluginJar.toFile())) {
            var manifestEntry = jar.getJarEntry(UI_PLUGIN_MANIFEST);

            assertThat(manifestEntry)
                .describedAs("JAR 应包含 %s", UI_PLUGIN_MANIFEST)
                .isNotNull();
            assertThat(jar.stream().map(java.util.jar.JarEntry::getName)
                .filter(name -> name.startsWith("console/")))
                .describedAs("已切换到 ui 资源目录时不应再打包 console/ 下的资源")
                .isEmpty();

            var manifest = read(jar, manifestEntry);
            assertThat(manifest)
                .describedAs("Halo 2.28 只加载 ESM 形态的插件前端产物")
                .contains("\"format\": \"esm\"");

            var entryName = firstMatch(ENTRY, manifest);
            var styleName = firstMatch(STYLE, manifest);
            assertThat(jar.getJarEntry("ui/" + normalize(entryName)))
                .describedAs("ui-plugin.json 声明的入口脚本必须真实存在于 JAR 内")
                .isNotNull();
            assertThat(jar.getJarEntry("ui/" + normalize(styleName)))
                .describedAs("ui-plugin.json 声明的样式表必须真实存在于 JAR 内")
                .isNotNull();
        }
    }

    private String read(JarFile jar, java.util.jar.JarEntry entry) throws IOException {
        try (var stream = jar.getInputStream(entry)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private String normalize(String relativePath) {
        return relativePath.startsWith("./") ? relativePath.substring(2) : relativePath;
    }

    private String firstMatch(Pattern pattern, String content) {
        var matcher = pattern.matcher(content);
        assertThat(matcher.find()).describedAs("未在 %s 中找到 %s", UI_PLUGIN_MANIFEST, pattern.pattern())
            .isTrue();
        return matcher.group(1);
    }
}
