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
package com.jagrosh.vortex.config;

/**
 * 追加の検査（SpamRule）1つの設定。
 *
 * @param limit   上限。上限の無い検査では0
 * @param strikes 違反したメッセージに与えるストライク。0なら無効
 */
public record SpamRuleSetting(int limit, int strikes)
{
    public final static SpamRuleSetting DISABLED = new SpamRuleSetting(0, 0);
    
    public boolean isEnabled()
    {
        return strikes > 0;
    }
}
