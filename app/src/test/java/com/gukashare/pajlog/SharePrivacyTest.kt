package com.gukashare.pajlog

import com.gukashare.pajlog.share.SharePrivacy
import org.junit.Assert.assertEquals
import org.junit.Test

class SharePrivacyTest {
    @Test
    fun maskNameKeepsSelfAndMasksOthers() {
        // 自己完整显示
        assertEquals("我的名字", SharePrivacy.maskName("我的名字", true))
        assertEquals("我", SharePrivacy.maskName("   ", true))
        // 其他玩家：只保留首字符
        assertEquals("玩＊", SharePrivacy.maskName("玩家", false))
        assertEquals("玩＊＊", SharePrivacy.maskName("玩家名", false))
        assertEquals("匿＊＊＊…", SharePrivacy.maskName("匿名的玩家", false))
        assertEquals("＊", SharePrivacy.maskName("玩", false))
        assertEquals("匿名", SharePrivacy.maskName("   ", false))
        assertEquals("玩＊＊", SharePrivacy.maskName("  玩家名  ", false))
        // 代理对（emoji/扩展汉字）按码点处理，不截断半个字符
        assertEquals("𠀀＊", SharePrivacy.maskName("𠀀𠀀", false))
    }
}
