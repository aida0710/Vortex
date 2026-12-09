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

/**
 * 設定の値が受け付けられないとき。メッセージは利用者にそのまま見せる英語の文。
 * Webの設定画面は、理由の種類（code）から自分の言語の文を出す。
 */
public class InvalidSettingException extends RuntimeException
{
    private final String code;
    
    /**
     * スラッシュコマンドの中だけで起きる理由に使う（Webの設定画面には届かない）。
     */
    public InvalidSettingException(String message)
    {
        this(null, message);
    }
    
    /**
     * @param code 理由の種類。Webの設定画面の文言の一覧（web/src/i18n の errors）のキーと対応する
     */
    public InvalidSettingException(String code, String message)
    {
        super(message);
        this.code = code;
    }
    
    /**
     * @return 理由の種類。付けていなければnull
     */
    public String getCode()
    {
        return code;
    }
}
