/*
 * Copyright 2012-2025 CodeLibs Project and the Others.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language
 * governing permissions and limitations under the License.
 */
package org.codelibs.fess;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.JarURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import org.junit.jupiter.api.Test;

/**
 * The CodeLibs libraries are published one by one, many of them as -SNAPSHOT, so a jar on the class path can have been
 * compiled against another version of a library than the one next to it. That compiles and packages without a word and
 * fails only when the call is made: after corelib changed CopyUtil.copy to return a long, a fess-crawler jar built
 * before the change threw NoSuchMethodError for every page it fetched. This test resolves the calls instead of waiting
 * for them.
 */
public class DependencyLinkageTest {

    private static final String PACKAGE_PREFIX = "org/codelibs/";

    private record MethodRef(String owner, String name, String descriptor) {
    }

    @Test
    public void test_codelibsJarsCallOnlyExistingMethods() throws IOException {
        final ClassLoader loader = getClass().getClassLoader();
        final Map<MethodRef, Boolean> resolved = new HashMap<>();
        final Set<String> missing = new TreeSet<>();
        for (final URL url : Collections.list(loader.getResources("META-INF/MANIFEST.MF"))) {
            if (!"jar".equals(url.getProtocol())) {
                continue;
            }
            final JarURLConnection connection = (JarURLConnection) url.openConnection();
            // A cached JarFile is the one the class loader reads from, so it must not be closed here.
            connection.setUseCaches(false);
            try (JarFile jar = connection.getJarFile()) {
                for (final JarEntry entry : Collections.list(jar.entries())) {
                    if (!entry.getName().startsWith(PACKAGE_PREFIX) || !entry.getName().endsWith(".class")) {
                        continue;
                    }
                    try (DataInputStream in = new DataInputStream(new BufferedInputStream(jar.getInputStream(entry)))) {
                        for (final MethodRef ref : readMethodRefs(in)) {
                            if (!resolved.computeIfAbsent(ref, key -> exists(loader, key))) {
                                missing.add(
                                        new File(jar.getName()).getName() + " calls " + ref.owner() + "." + ref.name() + ref.descriptor());
                            }
                        }
                    }
                }
            }
        }
        assertFalse(resolved.isEmpty(), "no call into " + PACKAGE_PREFIX + " was found, so nothing was checked");
        assertTrue(missing.isEmpty(),
                "A jar was built against another version of the library it calls. Publish it again, built against the current " + "one:\n"
                        + String.join("\n", missing));
    }

    /**
     * Reads the methods of CodeLibs classes that a class file refers to, from its constant pool.
     */
    private static List<MethodRef> readMethodRefs(final DataInputStream in) throws IOException {
        in.skipNBytes(8); // magic and version
        final int count = in.readUnsignedShort();
        final String[] texts = new String[count];
        final int[] tags = new int[count];
        final int[] first = new int[count];
        final int[] second = new int[count];
        for (int i = 1; i < count; i++) {
            tags[i] = in.readUnsignedByte();
            switch (tags[i]) {
            case 1 -> texts[i] = in.readUTF();
            case 7, 8, 16, 19, 20 -> first[i] = in.readUnsignedShort();
            case 15 -> in.skipNBytes(3);
            case 3, 4 -> in.skipNBytes(4);
            case 9, 10, 11, 12, 17, 18 -> {
                first[i] = in.readUnsignedShort();
                second[i] = in.readUnsignedShort();
            }
            case 5, 6 -> {
                in.skipNBytes(8);
                i++; // long and double take two entries
            }
            default -> throw new IOException("Unknown constant pool tag: " + tags[i]);
            }
        }
        final List<MethodRef> refs = new ArrayList<>();
        for (int i = 1; i < count; i++) {
            if (tags[i] == 10 || tags[i] == 11) { // Methodref, InterfaceMethodref
                final String owner = texts[first[first[i]]];
                if (owner.startsWith(PACKAGE_PREFIX)) {
                    refs.add(new MethodRef(owner, texts[first[second[i]]], texts[second[second[i]]]));
                }
            }
        }
        return refs;
    }

    private static boolean exists(final ClassLoader loader, final MethodRef ref) {
        try {
            final Class<?> owner = Class.forName(ref.owner().replace('/', '.'), false, loader);
            final MethodType type = MethodType.fromMethodDescriptorString(ref.descriptor(), loader);
            final MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            try {
                if ("<init>".equals(ref.name())) {
                    lookup.findConstructor(owner, type);
                } else {
                    lookup.findVirtual(owner, ref.name(), type);
                }
            } catch (final IllegalAccessException e) {
                // the method is there, though static or not public
            }
            return true;
        } catch (final ClassNotFoundException | NoSuchMethodException e) {
            return false;
        } catch (final TypeNotPresentException e) {
            // a class of an optional dependency may be absent, but a class of a CodeLibs library may not
            return !e.typeName().startsWith(PACKAGE_PREFIX.replace('/', '.'));
        } catch (final LinkageError e) {
            return true; // the signature needs a class that cannot be loaded without an optional dependency
        }
    }
}
