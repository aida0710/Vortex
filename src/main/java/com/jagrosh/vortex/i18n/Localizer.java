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
 * 1つの言語に決めた文の取り出し口。応答を組み立てる処理に渡す。
 */
public class Localizer
{
    private final Messages messages;
    private final Language language;
    
    public Localizer(Messages messages, Language language)
    {
        this.messages = messages;
        this.language = language;
    }
    
    /**
     * @param key  文の名前（messages_*.properties のキー）
     * @param args 文の中の {0}、{1} … に差し込む値
     */
    public String text(String key, Object... args)
    {
        return messages.text(language, key, args);
    }
    
    public Language language()
    {
        return language;
    }
}
