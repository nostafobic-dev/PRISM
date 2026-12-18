package dev.nostafobic.qefto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * beta49 (owner's beta log): the Library crashed on the phone. `VideoGroups.brackets` had a bare "}", which the JVM
 * (these tests) accepts and Android's ICU regex engine rejects, so `VideoGroups` failed to load. JVM tests can't run
 * ICU, so this reads every regex literal in the app and checks the two things ICU refuses: a "}" outside a class
 * that closes nothing, and a "{" that doesn't start a count like {2} or {1,3}.
 */
class Beta49Test {
    @Test fun theOldPatternIsCaught() {
        assertEquals(listOf(17), icuProblems("""\[[^\]]*]|\{[^}]*}|\([^)]*\)"""))
        assertEquals(emptyList<Int>(), icuProblems("""\[[^\]]*\]|\{[^}]*\}|\([^)]*\)"""))
        assertEquals(emptyList<Int>(), icuProblems("""(?i)\bS(\d{1,2})[\s.]*E(\d{1,3})\b[^\p{L}\p{N}]+[{}]x{2,}"""))
        assertEquals(listOf(1), icuProblems("x{y"))
    }

    @Test fun everyRegexInTheAppLoadsOnAndroid() {
        val sources = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("sources not found from ${File(".").absolutePath}", sources.size > 50)
        val tq = Regex.escape("\"\"\"")
        val raw = "$tq[\\s\\S]*?$tq"
        val quoted = "\"(?:[^\"\\\\\\n]|\\\\.)*\""
        val literal = Regex("(?:Regex|toRegex|Pattern\\.compile)\\s*\\(\\s*((?:$raw|$quoted)(?:\\s*\\+\\s*(?:$raw|$quoted))*)")
        val part = Regex("$tq([\\s\\S]*?)$tq|\"((?:[^\"\\\\\\n]|\\\\.)*)\"")
        var checked = 0
        val bad = ArrayList<String>()
        for (file in sources) for (m in literal.findAll(file.readText())) {
            val pattern = part.findAll(m.groupValues[1]).joinToString("") { p ->
                p.groupValues[1].ifEmpty { p.groupValues[2].replace(Regex("""\\(.)""")) { it.groupValues[1] } }
            }
            if ("\${" in pattern) continue
            checked++
            if (icuProblems(pattern).isNotEmpty()) bad += "${file.name}: $pattern"
        }
        assertTrue("only $checked patterns found", checked > 30)
        assertEquals(emptyList<String>(), bad)
    }

    /** Where ICU would refuse [p]: a bare "}" or a "{" that isn't a count, outside character classes. */
    private fun icuProblems(p: String): List<Int> {
        val out = ArrayList<Int>()
        var i = 0
        var depth = 0
        while (i < p.length) {
            val c = p[i]
            when {
                c == '\\' -> i += if (i + 2 < p.length && p[i + 1] in "pPNx" && p[i + 2] == '{') p.indexOf('}', i).let { if (it < 0) p.length - i else it - i + 1 } else 2
                depth > 0 -> { if (c == '[') depth++ else if (c == ']') depth--; i++ }
                c == '[' -> { depth = 1; i++; if (i < p.length && p[i] == '^') i++; if (i < p.length && p[i] == ']') i++ }
                c == '{' -> { val count = Regex("""\{\d+(,\d*)?\}""").matchAt(p, i); if (count == null) { out += i; i++ } else i = count.range.last + 1 }
                c == '}' -> { out += i; i++ }
                else -> i++
            }
        }
        return out
    }
}
