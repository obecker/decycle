package de.obqo.decycle.report;

import static java.lang.ClassLoader.getPlatformClassLoader;
import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;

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
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ResourcesExtractorTest {

    @Test
    void shouldReadResourceAfterAnotherClassLoaderCloses(@TempDir final Path tempDir) throws Exception {
        final String resourcePath = "report/custom.js";
        final String resourceName = "/" + resourcePath;
        final String javascript = "var answer = 42;";
        final Path jar = tempDir.resolve("resources.jar");
        createJar(jar, resourcePath, javascript);

        final URL jarUrl = jar.toUri().toURL();
        try (final URLClassLoader firstLoader = new URLClassLoader(new URL[] { jarUrl }, getPlatformClassLoader());
             final InputStream cachedStream = requireNonNull(firstLoader.getResourceAsStream(resourcePath));
             final URLClassLoader resourceLoader = new URLClassLoader(new URL[] { jarUrl }, getPlatformClassLoader()) {
                    @Override
                    public URL getResource(final String name) {
                        final URL resource = super.getResource(name);
                        if (!resourcePath.equals(name) || resource == null) {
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
            final Class<?> extractor = resourceLoader.loadClass(ResourcesExtractor.class.getName());
            final Method getResourceAsString = extractor.getDeclaredMethod("getResourceAsString", String.class);
            getResourceAsString.setAccessible(true);

            assertThat(getResourceAsString.invoke(null, resourceName)).isEqualTo(javascript);
        }
    }

    private static void createJar(final Path jar, final String resourceName, final String javascript)
            throws IOException {
        try (final JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar));
             final InputStream extractor = requireNonNull(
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
