package de.obqo.decycle.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import j2html.utils.JSMin;

class ResourcesExtractorTest {

    @Test
    void shouldCopyLocalResourceAfterAnotherClassLoaderCloses(@TempDir final Path tempDir) throws Exception {
        final String resourceName = "report/custom.js";
        final String javascript = "var answer = 42;";
        final Path jar = tempDir.resolve("resources.jar");
        createJar(jar, resourceName, javascript);

        final URL jarUrl = jar.toUri().toURL();
        final URL j2htmlUrl = JSMin.class.getProtectionDomain().getCodeSource().getLocation();
        final AtomicBoolean firstLoaderClosed = new AtomicBoolean();
        try (final URLClassLoader firstLoader = new URLClassLoader(new URL[] {jarUrl}, ClassLoader.getPlatformClassLoader());
                final InputStream cachedStream = Objects.requireNonNull(firstLoader.getResourceAsStream(resourceName));
                final URLClassLoader extractorLoader = new URLClassLoader(
                        new URL[] {jarUrl, j2htmlUrl}, ClassLoader.getPlatformClassLoader()) {
                    @Override
                    public URL getResource(final String name) {
                        final URL resource = super.getResource(name);
                        if (!resourceName.equals(name) || resource == null) {
                            return resource;
                        }
                        try {
                            return new URL(null, resource.toExternalForm(), new URLStreamHandler() {
                                @Override
                                protected URLConnection openConnection(final URL url) {
                                    return new URLConnection(url) {
                                        @Override
                                        public void connect() {
                                        }

                                        @Override
                                        public InputStream getInputStream() throws IOException {
                                            final URLConnection connection = resource.openConnection();
                                            connection.setUseCaches(getUseCaches());
                                            final InputStream stream = connection.getInputStream();
                                            try {
                                                // Close the other loader after opening the stream, but before reading it.
                                                firstLoader.close();
                                                firstLoaderClosed.set(true);
                                            } catch (final IOException e) {
                                                stream.close();
                                                throw e;
                                            }
                                            return stream;
                                        }
                                    };
                                }
                            });
                        } catch (final IOException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                }) {
            final Class<?> extractor = extractorLoader.loadClass(ResourcesExtractor.class.getName());
            final Method copy = extractor.getDeclaredMethod("copyLocalResource", File.class, String.class);
            copy.setAccessible(true);
            copy.invoke(null, tempDir.toFile(), "custom.js");

            assertThat(firstLoaderClosed).isTrue();
            assertThat(Files.readString(tempDir.resolve("custom.js"))).isEqualTo("var answer=42;");
        }
    }

    private static void createJar(final Path jar, final String resourceName, final String javascript) throws IOException {
        try (final JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar));
                final InputStream extractor = Objects.requireNonNull(
                        ResourcesExtractor.class.getResourceAsStream("ResourcesExtractor.class"))) {
            out.putNextEntry(new JarEntry(ResourcesExtractor.class.getName().replace('.', '/') + ".class"));
            extractor.transferTo(out);
            out.closeEntry();
            out.putNextEntry(new JarEntry(resourceName));
            out.write(javascript.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
    }
}
