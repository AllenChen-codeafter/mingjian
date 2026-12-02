package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptionTextFormatterTest {
    @Test
    fun uppercaseEnglish_usesSentenceCaseAndKeepsAcronyms() {
        assertEquals(
            "This is BBC world service. This is news!",
            TranscriptionTextFormatter.format("THIS IS BBC WORLD SERVICE. THIS IS NEWS!"),
        )
    }

    @Test
    fun pronounsContractionsAndUsContextArePreserved() {
        assertEquals(
            "I'm here and I know this is us. This is the US.",
            TranscriptionTextFormatter.format("I'M HERE AND I KNOW THIS IS US. THIS IS THE US."),
        )
    }

    @Test
    fun chineseAndBbcRemainReadable() {
        assertEquals("你好 BBC 世界", TranscriptionTextFormatter.format("你好 BBC 世界"))
    }

    @Test
    fun existingMixedCaseIsNotRewritten() {
        assertEquals("BBC World Service Live", TranscriptionTextFormatter.format("BBC World Service Live"))
    }

    @Test
    fun decimalPointDoesNotCapitalizeTheNextWord() {
        assertEquals(
            "Version 3.14 is ready",
            TranscriptionTextFormatter.format("VERSION 3.14 IS READY"),
        )
    }

    @Test
    fun unterminatedEndpointBlocksMergeWithoutFalseCapital() {
        val first = TranscriptionTextFormatter.appendBlocks(
            emptyList(),
            TranscriptionTextFormatter.format("THIS IS BBC"),
        )
        val second = TranscriptionTextFormatter.appendBlocks(
            first,
            TranscriptionTextFormatter.format("WORLD SERVICE", atSentenceStart = false),
        )
        assertEquals(listOf("This is BBC world service"), second)
    }

    @Test
    fun realTerminalPunctuationCreatesSemanticBlocks() {
        val result = TranscriptionTextFormatter.appendBlocks(
            emptyList(),
            "This is BBC news. Next sentence starts here.",
        )
        assertEquals(listOf("This is BBC news.", "Next sentence starts here."), result)
    }

    @Test
    fun decimalPointDoesNotSplitDisplayBlocks() {
        assertEquals(
            listOf("Version 3.14 is ready"),
            TranscriptionTextFormatter.appendBlocks(emptyList(), "Version 3.14 is ready"),
        )
    }

    @Test
    fun chineseContinuationDoesNotGainASpace() {
        assertEquals(
            listOf("你好世界"),
            TranscriptionTextFormatter.appendBlocks(listOf("你好"), "世界"),
        )
    }

    @Test
    fun englishPunctuationGuardRejectsChineseMixedText() {
        assertEquals(true, TranscriptionTextFormatter.isEnglish("BBC NEWS"))
        assertEquals(false, TranscriptionTextFormatter.isEnglish("你好 BBC"))
    }
}
