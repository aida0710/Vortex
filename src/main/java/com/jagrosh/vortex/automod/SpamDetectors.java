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
package com.jagrosh.vortex.automod;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * メッセージの本文だけから決まる、スパムの判定。Discordに依存しない。
 */
public final class SpamDetectors
{
    // 絵文字1個。肌の色や異体字セレクタ、ZWJでつないだ絵文字（家族など）は1個と数える。国旗は地域の記号2つで1個。
    // Discordのカスタム絵文字（<:name:id>、<a:name:id>）と、キーキャップ（1️⃣）も1個。
    // ★ ♪ ♡ © のように、ふつうは文字として表示される記号は、絵文字の異体字セレクタ（U+FE0F）が付いたときだけ数える
    private final static String EMOJI_START = "(?:\\p{IsEmoji_Presentation}|\\p{IsEmoji}\\uFE0F)\\p{IsEmoji_Modifier}?";
    private final static String JOINED_EMOJI = "\\u200D\\p{IsExtended_Pictographic}[\\uFE0F\\p{IsEmoji_Modifier}]?";
    private final static Pattern EMOJI = Pattern.compile("<a?:\\w+:\\d+>|[\\x{1F1E6}-\\x{1F1FF}]{2}|[0-9#*]\\uFE0F?\\u20E3|" 
            + EMOJI_START + "(?:" + JOINED_EMOJI + ")*");
    
    // 大文字の割合を数える前に除くもの。カスタム絵文字の名前、メンション、リンクの中の大文字は、書いた人の文ではない
    private final static Pattern NOT_PROSE = Pattern.compile("<a?:\\w+:\\d+>|<[@#][!&]?\\d+>|https?://\\S+");
    // 英字がこれより少ない文（「OK」「GG」や、日本語に混ざった略語）は、大文字の割合を判定しない
    private final static int MIN_LETTERS_FOR_CAPS = 10;
    
    // 1文字にこれ以上の結合文字が続いたらZalgoとみなす。タイ語やベトナム語の正しい表記は、多くても2〜3個
    private final static int ZALGO_STACKED_MARKS = 4;
    
    // Discordのトークンの形: 「ユーザーIDのBase64」.「発行時刻」.「署名」
    private final static Pattern TOKEN_SHAPE = Pattern.compile("(?<![\\w-])([A-Za-z0-9_-]{23,28})\\.[A-Za-z0-9_-]{6,7}\\.[A-Za-z0-9_-]{27,}");
    // DiscordのユーザーIDの桁数の下限
    private final static int MIN_USER_ID_DIGITS = 17;
    
    private final static Pattern LINK = Pattern.compile("(?i)\\bhttps?://\\S+");
    
    private SpamDetectors() {}
    
    public static int countEmojis(String text)
    {
        Matcher matcher = EMOJI.matcher(text);
        int count = 0;
        while(matcher.find())
            count++;
        return count;
    }
    
    /**
     * @return 英字のうち大文字の割合（0〜100）。英字が少なくて判定しない文なら-1
     */
    public static int uppercasePercent(String text)
    {
        String prose = NOT_PROSE.matcher(text).replaceAll(" ");
        int letters = 0, uppercase = 0;
        for(int i = 0; i < prose.length(); i++)
        {
            char character = prose.charAt(i);
            boolean isUppercase = character >= 'A' && character <= 'Z';
            if(isUppercase || (character >= 'a' && character <= 'z'))
                letters++;
            if(isUppercase)
                uppercase++;
        }
        return letters < MIN_LETTERS_FOR_CAPS ? -1 : uppercase * 100 / letters;
    }
    
    /**
     * @return 結合文字を何重にも重ねた文字（Zalgo）を含むならtrue
     */
    public static boolean containsZalgo(String text)
    {
        int stacked = 0;
        for(int offset = 0; offset < text.length(); )
        {
            int codePoint = text.codePointAt(offset);
            offset += Character.charCount(codePoint);
            stacked = isStackingMark(codePoint) ? stacked + 1 : 0;
            if(stacked >= ZALGO_STACKED_MARKS)
                return true;
        }
        return false;
    }
    
    private static boolean isStackingMark(int codePoint)
    {
        int type = Character.getType(codePoint);
        if(type != Character.NON_SPACING_MARK && type != Character.ENCLOSING_MARK)
            return false;
        // 絵文字の異体字セレクタと、かなの濁点・半濁点の結合文字は、飾りのための重ね書きではない
        boolean isVariationSelector = codePoint >= 0xFE00 && codePoint <= 0xFE0F;
        boolean isKanaVoicingMark = codePoint == 0x3099 || codePoint == 0x309A;
        return !isVariationSelector && !isKanaVoicingMark;
    }
    
    /**
     * @return Discordのトークン（Botやアカウントのログインに使う秘密の文字列）を含むならtrue。
     *         形だけでなく、先頭の部分がユーザーIDをBase64にしたものであることも確かめる（似た形の文字列での誤検知を減らす）
     */
    public static boolean containsDiscordToken(String text)
    {
        Matcher candidate = TOKEN_SHAPE.matcher(text);
        while(candidate.find())
            if(isEncodedUserId(candidate.group(1)))
                return true;
        return false;
    }
    
    private static boolean isEncodedUserId(String base64)
    {
        try
        {
            String decoded = new String(Base64.getUrlDecoder().decode(base64), StandardCharsets.US_ASCII);
            return decoded.length() >= MIN_USER_ID_DIGITS && decoded.chars().allMatch(Character::isDigit);
        }
        catch(IllegalArgumentException notBase64)
        {
            return false;
        }
    }
    
    public static boolean containsLink(String text)
    {
        return LINK.matcher(text).find();
    }
}
