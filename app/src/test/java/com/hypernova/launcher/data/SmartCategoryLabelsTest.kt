package com.hypernova.launcher.data

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

// Smart folders are named, found and dismissed by their label, so two
// categories sharing one made two folders that changed and went together
// (B1: Maps and Travel were both "Travel").
class SmartCategoryLabelsTest {

    @Test
    fun `every smart folder category has its own label`() {
        val strings = File("src/main/res/values/strings.xml")
        assertTrue("run from the app module", strings.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(strings)
        val nodes = doc.getElementsByTagName("string")
        val labels = (0 until nodes.length).map { nodes.item(it) as Element }
            .filter { it.getAttribute("name").startsWith("category_") }
            .associate { it.getAttribute("name") to it.textContent.trim() }
        assertTrue(labels.size >= SmartCategory.entries.size)
        val shared = labels.entries.groupBy({ it.value.lowercase() }, { it.key }).filterValues { it.size > 1 }
        assertEquals(emptyMap<String, List<String>>(), shared)
    }
}
