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

/**
 * メッセージの量や見た目で判定する、AutoModの追加の検査。どれも既定では無効で、サーバーごとにストライクの数を決めて有効にする。
 */
public enum SpamRule
{
    /** 1つのメッセージの絵文字の数が上限を超えている */
    EMOJIS("emojis", 1, 3, 200, 10),
    /** 英字のうち大文字の割合（%）が上限以上 */
    CAPS("caps", 2, 50, 100, 70),
    /** 結合文字を何重にも重ねた文字（Zalgo）を含む */
    ZALGO("zalgo", 3),
    /** リンクを含む */
    LINKS("links", 4),
    /** 短い時間に送った添付ファイルの数が上限を超えている */
    ATTACHMENTS("attachments", 5, 2, 50, 5),
    /** 短い時間に送ったメッセージの数が上限を超えている */
    FLOOD("flood", 6, 3, 50, 7);
    
    /** コマンドのサブコマンド名、APIのキー、文言のキーに使う名前 */
    public final String key;
    /** データベースに保存する番号。並べ替えても変わらないよう、順番（ordinal）とは別に持つ */
    public final int id;
    /** 上限を設定できる検査なら、設定できる上限の範囲。上限の無い検査では両方0 */
    public final int minLimit, maxLimit;
    /** 上限を指定せずに有効にしたときの上限 */
    public final int defaultLimit;
    
    SpamRule(String key, int id)
    {
        this(key, id, 0, 0, 0);
    }
    
    SpamRule(String key, int id, int minLimit, int maxLimit, int defaultLimit)
    {
        this.key = key;
        this.id = id;
        this.minLimit = minLimit;
        this.maxLimit = maxLimit;
        this.defaultLimit = defaultLimit;
    }
    
    public boolean hasLimit()
    {
        return maxLimit > 0;
    }
    
    /**
     * @return key に対応する検査。無ければnull
     */
    public static SpamRule ofKey(String key)
    {
        for(SpamRule rule: values())
            if(rule.key.equals(key))
                return rule;
        return null;
    }
    
    /**
     * @return データベースの番号に対応する検査。無ければnull
     */
    public static SpamRule ofId(int id)
    {
        for(SpamRule rule: values())
            if(rule.id == id)
                return rule;
        return null;
    }
}
