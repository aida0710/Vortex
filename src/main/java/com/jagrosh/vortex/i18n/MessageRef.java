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
 * 文に差し込む値として渡す、別の文への参照。差し込むときに、同じ言語でその文に置き換わる
 * （「{0} は 1〜100 の範囲で指定してください」の {0} に、設定項目の名前を入れるときなど）。
 */
public record MessageRef(String key) {}
