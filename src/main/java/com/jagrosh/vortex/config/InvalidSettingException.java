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
package com.jagrosh.vortex.config;

import com.jagrosh.vortex.i18n.Localizer;

/**
 * 設定の値が受け付けられないとき。理由は文言の一覧（messages_*.properties の settingError.*）のキーで持ち、
 * 見せる相手の言語で文にする（スラッシュコマンドならサーバーの言語、Webの設定画面なら画面の言語）。
 */
public class InvalidSettingException extends RuntimeException
{
    private final String key;
    private final Object[] args;
    
    /**
     * @param key  理由の文のキー（settingError. の後ろの部分）
     * @param args 文に差し込む値
     */
    public InvalidSettingException(String key, Object... args)
    {
        super(key);
        this.key = key;
        this.args = args;
    }
    
    /**
     * @return 理由を、渡された言語の文にしたもの
     */
    public String describe(Localizer t)
    {
        return t.text("settingError." + key, args);
    }
}
