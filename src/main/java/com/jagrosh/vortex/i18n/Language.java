/*
 * Copyright 2018 John Grosh (jagrosh).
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
package com.jagrosh.vortex.i18n;

/**
 * BotがDiscordで返す文の言語。サーバーごとに選べる。
 */
public enum Language
{
    ENGLISH("en", "English"),
    JAPANESE("ja", "日本語");
    
    /** 設定やDBに保存するときの名前（en、ja） */
    public final String code;
    /** その言語での自分の名前 */
    public final String displayName;
    
    Language(String code, String displayName)
    {
        this.code = code;
        this.displayName = displayName;
    }
    
    /**
     * @return code に対応する言語。対応する言語が無ければnull
     */
    public static Language ofCode(String code)
    {
        for(Language language: values())
            if(language.code.equals(code))
                return language;
        return null;
    }
}
