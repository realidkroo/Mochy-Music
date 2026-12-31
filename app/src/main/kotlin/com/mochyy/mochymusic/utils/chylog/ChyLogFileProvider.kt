package com.mochyy.mochymusic.utils.chylog

// hands out the scrubbed log copies from chy'logs' own process, so sharing works even when the app itself won't start
class ChyLogFileProvider : androidx.core.content.FileProvider()
