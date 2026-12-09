/*
 * Copyright 2026 Masaki Aida.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.jagrosh.vortex;

import com.jagrosh.vortex.automod.RateWindow;
import com.jagrosh.vortex.automod.SpamDetectors;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.Test;
import static org.junit.Assert.*;

public class SpamDetectorsTest
{
    @Test
    public void emojisJoinedIntoOneGlyphCountAsOne()
    {
        assertEquals(0, SpamDetectors.countEmojis("こんにちは 123 #1 (c)"));
        assertEquals(3, SpamDetectors.countEmojis("😀😀😀"));
        assertEquals(1, SpamDetectors.countEmojis("👨‍👩‍👧‍👦"));
        assertEquals(1, SpamDetectors.countEmojis("👍🏽"));
        assertEquals(1, SpamDetectors.countEmojis("🇯🇵"));
        assertEquals(2, SpamDetectors.countEmojis("<:mochi:123456789012345678> <a:spin:123456789012345678>"));
        assertEquals(1, SpamDetectors.countEmojis("❤️"));
        assertEquals(1, SpamDetectors.countEmojis("1️⃣"));
    }
    
    @Test
    public void ordinarySymbolsUsedInJapaneseTextAreNotEmojis()
    {
        assertEquals(0, SpamDetectors.countEmojis("★★★★★ ☆ ♪♪ ♡ ♥ © ® ™ ※ → ○ ● ◎ △ ▼ 〒"));
        assertEquals(0, SpamDetectors.countEmojis("今日は楽しかった♪♪♪ ありがとう★"));
    }
    
    @Test
    public void capsAreJudgedOnlyWhenThereAreEnoughLetters()
    {
        assertEquals(-1, SpamDetectors.uppercasePercent("OK"));
        assertEquals(-1, SpamDetectors.uppercasePercent("今日はGGでした。NICE!"));
        assertEquals(100, SpamDetectors.uppercasePercent("BUY CHEAP NITRO NOW"));
        assertEquals(0, SpamDetectors.uppercasePercent("this is a normal sentence"));
        assertEquals(-1, SpamDetectors.uppercasePercent("<:BIGEMOJINAME:123456789012345678> https://EXAMPLE.COM/ABCDEFGHIJK"));
    }
    
    @Test
    public void zalgoIsDetectedButOrdinaryCombiningMarksAreNot()
    {
        assertTrue(SpamDetectors.containsZalgo("Z͑ͫ̓ͪ̂àlgo"));
        assertFalse(SpamDetectors.containsZalgo("こんにちは、がぎぐげご ぱぴぷぺぽ"));
        assertFalse(SpamDetectors.containsZalgo("がぎぐげご")); // 濁点を結合文字で書いたかな
        assertFalse(SpamDetectors.containsZalgo("ที่นี่ น้ำ ผู้ใหญ่ ก็")); // タイ語
        assertFalse(SpamDetectors.containsZalgo("Tiếng Việt, café, naïve"));
        assertFalse(SpamDetectors.containsZalgo("❤️❤️❤️❤️❤️ 👨‍👩‍👧‍👦"));
    }
    
    @Test
    public void discordTokensAreFoundButSimilarLookingTextIsNot()
    {
        // 本物の形のトークンを、その場で組み立てる（ソースに書くと、秘密の検査に掛かる）
        String userIdPart = Base64.getUrlEncoder().withoutPadding().encodeToString("123456789012345678".getBytes(StandardCharsets.US_ASCII));
        String token = userIdPart + "." + "AbCdEf" + "." + "x".repeat(27);
        assertTrue(SpamDetectors.containsDiscordToken("token = " + token));
        assertTrue(SpamDetectors.containsDiscordToken("client.run('" + token + "')"));
        assertFalse(SpamDetectors.containsDiscordToken("aaaaaaaaaaaaaaaaaaaaaaaa.bbbbbb.ccccccccccccccccccccccccccc"));
        assertFalse(SpamDetectors.containsDiscordToken("https://example.com/files/report-2026-final.version2.pdf"));
        assertFalse(SpamDetectors.containsDiscordToken("こんにちは。今日は 1.2.3 を公開しました。"));
    }
    
    @Test
    public void linksAreFound()
    {
        assertTrue(SpamDetectors.containsLink("見て https://example.com/a"));
        assertTrue(SpamDetectors.containsLink("HTTP://EXAMPLE.COM"));
        assertFalse(SpamDetectors.containsLink("example.com は安全ですか"));
    }
    
    @Test
    public void rateWindowCountsOnlyRecentItems()
    {
        RateWindow window = new RateWindow(10_000);
        assertEquals(2, window.add("guild:user", 0, 2));
        assertEquals(5, window.add("guild:user", 5_000, 3));
        assertEquals(1, window.add("guild:other", 5_000, 1));
        assertEquals(4, window.add("guild:user", 10_000, 1)); // 0秒の2個は、10秒たったので数えない
        window.reset("guild:user");
        assertEquals(1, window.add("guild:user", 10_001, 1));
    }
}
