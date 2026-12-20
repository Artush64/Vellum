package com.designviewer.app.parser

import org.w3c.dom.Document
import org.xml.sax.EntityResolver
import org.xml.sax.SAXException
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Hardened XML parser helper that disables DTDs, external entities, and XInclude
 * to prevent XXE and entity-expansion attacks across all pure-Kotlin and Android parsers.
 */
object SafeXml {

    fun newSecureDocumentBuilder(namespaceAware: Boolean = true): DocumentBuilder {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = namespaceAware
        }
        // Android's Harmony/Expat DocumentBuilderFactoryImpl throws UnsupportedOperationException
        // ("This parser does not support specification 'Unknown' version '0.0'") on setXIncludeAware(false),
        // so optional factory flags must be guarded via runCatching.
        runCatching { factory.isExpandEntityReferences = false }
        runCatching { factory.isXIncludeAware = false }
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }

        return factory.newDocumentBuilder().apply {
            setEntityResolver(EntityResolver { _, _ ->
                throw SAXException("External XML entities are disabled")
            })
        }
    }

    fun parse(bytes: ByteArray, namespaceAware: Boolean = true): Document {
        if (containsDoctypeOrEntity(bytes)) {
            throw IllegalArgumentException("XML DOCTYPE/ENTITY declarations are not permitted")
        }
        return newSecureDocumentBuilder(namespaceAware = namespaceAware)
            .parse(ByteArrayInputStream(bytes))
    }

    private val DOCTYPE_SUFFIX = "doctype".toByteArray(StandardCharsets.US_ASCII)
    private val ENTITY_SUFFIX = "entity".toByteArray(StandardCharsets.US_ASCII)

    private fun containsDoctypeOrEntity(bytes: ByteArray): Boolean {
        val limit = bytes.size - 8 // minimum length for "<!entity"
        var i = 0
        while (i <= limit) {
            if (bytes[i] == '<'.code.toByte() && bytes[i + 1] == '!'.code.toByte()) {
                if (matchesAsciiLower(bytes, i + 2, DOCTYPE_SUFFIX) ||
                    matchesAsciiLower(bytes, i + 2, ENTITY_SUFFIX)
                ) {
                    return true
                }
            }
            i++
        }
        return false
    }

    private fun matchesAsciiLower(haystack: ByteArray, offset: Int, needleLower: ByteArray): Boolean {
        if (offset + needleLower.size > haystack.size) return false
        for (j in needleLower.indices) {
            var b = haystack[offset + j].toInt() and 0xFF
            if (b in 65..90) b += 32
            if (b != (needleLower[j].toInt() and 0xFF)) return false
        }
        return true
    }
}
