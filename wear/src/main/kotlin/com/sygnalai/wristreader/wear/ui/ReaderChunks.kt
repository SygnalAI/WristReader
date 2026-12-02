package com.sygnalai.wristreader.wear.ui

/**
 * Splits one paragraph into list items of at most [maxChars] so the reader's LazyColumn can virtualize
 * long text pasted without blank lines. Prefers line breaks; a single over-long line is cut after a space.
 * Chunks from line breaks rejoin with "\n"; pieces of one long line rejoin with "".
 */
fun readerChunks(text: String, maxChars: Int = 2000): List<String> {
    if (text.length <= maxChars) return listOf(text)
    val chunks = mutableListOf<String>()
    val current = StringBuilder()
    for (line in text.split('\n')) {
        if (line.length > maxChars) {
            if (current.isNotEmpty()) { chunks += current.toString(); current.clear() }
            chunks += splitLongLine(line, maxChars)
            continue
        }
        val extra = if (current.isEmpty()) line.length else line.length + 1
        if (current.length + extra > maxChars) { chunks += current.toString(); current.clear() }
        if (current.isNotEmpty()) current.append('\n')
        current.append(line)
    }
    if (current.isNotEmpty()) chunks += current.toString()
    return chunks
}

private fun splitLongLine(line: String, maxChars: Int): List<String> {
    val parts = mutableListOf<String>()
    var start = 0
    while (line.length - start > maxChars) {
        val window = line.substring(start, start + maxChars)
        val cut = window.lastIndexOf(' ').takeIf { it > 0 }?.plus(1) ?: maxChars
        parts += line.substring(start, start + cut)
        start += cut
    }
    parts += line.substring(start)
    return parts
}
