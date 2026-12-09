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

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Set;

/**
 * BotがDiscordで返す文の一覧。言語ごとの文は、クラスパスの messages_&lt;言語&gt;.properties にある。
 * 文の中の {0}、{1} … に、渡された値を順に差し込む。
 */
public class Messages
{
    private final Map<Language,Properties> catalogs = new EnumMap<>(Language.class);
    
    private final static Pattern PLACEHOLDER = Pattern.compile("\\{(\\d)\\}");
    
    public Messages()
    {
        for(Language language: Language.values())
            catalogs.put(language, load(language));
    }
    
    private static Properties load(Language language)
    {
        String resource = "/messages_" + language.code + ".properties";
        try(InputStream stream = Messages.class.getResourceAsStream(resource))
        {
            if(stream == null)
                throw new IllegalStateException("Missing message catalog " + resource);
            Properties properties = new Properties();
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return properties;
        }
        catch(IOException failure)
        {
            throw new UncheckedIOException(failure);
        }
    }
    
    /**
     * @param key  文の名前（messages_*.properties のキー）
     * @param args 文の中の {0}、{1} … に差し込む値
     * @return その言語の文。キーが無いのは実装の誤りなので、例外にする
     */
    public String text(Language language, String key, Object... args)
    {
        String template = catalogs.get(language).getProperty(key);
        if(template == null)
            throw new IllegalArgumentException("Unknown message key '" + key + "' for " + language);
        Object[] resolved = new Object[args.length];
        for(int i = 0; i < args.length; i++)
            resolved[i] = args[i] instanceof MessageRef ref ? text(language, ref.key()) : args[i];
        return fill(template, resolved);
    }
    
    /**
     * @return その言語の文。キーが無ければnull（コマンドの説明の訳のように、無くてもよいものに使う）
     */
    public String textOrNull(Language language, String key)
    {
        return catalogs.get(language).getProperty(key);
    }
    
    public Set<String> keys(Language language)
    {
        return catalogs.get(language).stringPropertyNames();
    }
    
    /**
     * java.text.MessageFormat は使わない。アポストロフィ（won't など）を特別扱いして、差し込みが効かなくなるため。
     */
    static String fill(String template, Object... args)
    {
        // 差し込む値（理由や名前）に {1} のような文字列が入っていても置き換えないよう、文の側を1回だけ走査する
        Matcher placeholder = PLACEHOLDER.matcher(template);
        StringBuilder filled = new StringBuilder();
        while(placeholder.find())
        {
            int index = Integer.parseInt(placeholder.group(1));
            String value = index < args.length ? String.valueOf(args[index]) : placeholder.group();
            placeholder.appendReplacement(filled, Matcher.quoteReplacement(value));
        }
        placeholder.appendTail(filled);
        return filled.toString();
    }
}
