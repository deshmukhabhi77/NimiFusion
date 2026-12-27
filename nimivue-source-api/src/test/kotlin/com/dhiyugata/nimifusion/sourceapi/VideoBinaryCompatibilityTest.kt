package com.dhiyugata.nimifusion.sourceapi

import eu.kanade.tachiyomi.animesource.model.Video
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.URLClassLoader
import java.nio.file.Files
import javax.tools.ToolProvider

/** Compile against minimal historical constructor descriptors, then run only the probe against the real API. */
class VideoBinaryCompatibilityTest {
    private fun probe(level: Int): Video {
        val root = Files.createTempDirectory("nimivue-abi-$level")
        try {
            val headers = root.resolve("okhttp3/Headers.java")
            Files.createDirectories(headers.parent)
            Files.writeString(headers, "package okhttp3; public class Headers {}")
            val json = root.resolve("kotlinx/serialization/json/JsonObject.java")
            Files.createDirectories(json.parent)
            Files.writeString(json, "package kotlinx.serialization.json; public class JsonObject { public JsonObject(java.util.Map v) {} }")
            val common = "String u,String t,Integer r,Integer b,okhttp3.Headers h,boolean p,java.util.List s,java.util.List a,java.util.List ts,java.util.List m,java.util.List fs,java.util.List fv,String d,boolean i"
            val params = if (level == 14) "String page,String quality,String media,okhttp3.Headers h,java.util.List s,java.util.List a" else common + if (level == 17) ",kotlinx.serialization.json.JsonObject memo" else ""
            val stub = root.resolve("eu/kanade/tachiyomi/animesource/model/Video.java")
            Files.createDirectories(stub.parent)
            Files.writeString(stub, "package eu.kanade.tachiyomi.animesource.model; public class Video { public Video($params) {} }")
            val args = if (level == 14) "\"https://page.invalid/\",\"ABI14\",\"https://media.invalid/\",null,java.util.Collections.emptyList(),java.util.Collections.emptyList()" else
                "\"https://media.invalid/\",\"ABI$level\",720,null,null,false,java.util.Collections.emptyList(),java.util.Collections.emptyList(),java.util.Collections.emptyList(),java.util.Collections.emptyList(),java.util.Collections.emptyList(),java.util.Collections.emptyList(),\"\",true" +
                    if (level == 17) ",new kotlinx.serialization.json.JsonObject(java.util.Collections.emptyMap())" else ""
            val source = root.resolve("Probe.java")
            Files.writeString(source, "package compat; public class Probe { public static Object create() { return new eu.kanade.tachiyomi.animesource.model.Video($args); } }")
            val classes = root.resolve("compile-only")
            Files.createDirectories(classes)
            val errors = ByteArrayOutputStream()
            val compiler = checkNotNull(ToolProvider.getSystemJavaCompiler()) { "JDK compiler required" }
            assertEquals(errors.toString(), 0, compiler.run(null, errors, errors, "-d", classes.toString(), headers.toString(), json.toString(), stub.toString(), source.toString()))
            // Exclude every API stub from runtime. Only the newly compiled extension probe is loadable here.
            val runtime = root.resolve("runtime/compat")
            Files.createDirectories(runtime)
            Files.copy(classes.resolve("compat/Probe.class"), runtime.resolve("Probe.class"))
            URLClassLoader(arrayOf(runtime.parent.toUri().toURL()), Video::class.java.classLoader).use { loader ->
                return loader.loadClass("compat.Probe").getMethod("create").invoke(null) as Video
            }
        } finally { Files.walk(root).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } } }
    }

    @Test fun compiledApi14ConstructorCallLinks() { assertEquals("ABI14", probe(14).videoTitle) }
    @Test fun compiledApi16HiddenConstructorCallLinks() { assertEquals("ABI16", probe(16).videoTitle) }
    @Test fun compiledApi17ConstructorCallLinks() { assertEquals("ABI17", probe(17).videoTitle) }
}
