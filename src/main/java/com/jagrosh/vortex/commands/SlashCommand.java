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
package com.jagrosh.vortex.commands;

import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * スラッシュコマンド1つ分の定義と処理。
 */
public interface SlashCommand
{
    /**
     * @return Discordへ登録するコマンドの定義（名前、説明、引数、既定の権限）
     */
    SlashCommandData data();
    
    /**
     * コマンドを実行する。3秒以内に応答（reply か deferReply）を返すこと。
     * 呼ばれるのはサーバー内からだけで、実行者の権限は {@link #isAllowed} で確認済み。
     */
    void execute(SlashCommandInteractionEvent event);
    
    /**
     * @return 実行者がこのコマンドを使ってよいならtrue。
     *         Discord側の既定の権限はサーバーの設定で変えられるので、ここでも必ず確かめる
     */
    boolean isAllowed(SlashCommandInteractionEvent event);
}
