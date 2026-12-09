/*
 * Copyright 2016-2021 John Grosh (jagrosh).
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
package com.jagrosh.vortex.moderation;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * コマンドの文字列引数から、対象のユーザーIDを取り出す。
 * スラッシュコマンドのユーザー型の引数は1人しか選べないので、複数人を一度に処罰するコマンドは文字列で受ける。
 */
public class UserIdList
{
    private final static Pattern MENTION_OR_ID = Pattern.compile("<@!?(\\d{17,20})>|\\b(\\d{17,20})\\b");
    
    /**
     * @param input メンション（&lt;@ID&gt;）やIDを、空白やカンマで区切って並べた文字列
     * @return 出てきた順のユーザーID（重複なし）
     */
    public static Set<Long> parse(String input)
    {
        Set<Long> userIds = new LinkedHashSet<>();
        Matcher matcher = MENTION_OR_ID.matcher(input);
        while(matcher.find())
            userIds.add(Long.parseUnsignedLong(matcher.group(1) != null ? matcher.group(1) : matcher.group(2)));
        return userIds;
    }
}
