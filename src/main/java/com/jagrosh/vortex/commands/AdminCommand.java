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

import com.jagrosh.vortex.Vortex;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

/**
 * サーバーの設定を変えるコマンドの共通部分。「サーバー管理」の権限を持つ人だけが使える
 * （モデレーターロールでは使えない。モデレーターが自分で処罰の基準を変えられないようにするため）。
 */
public abstract class AdminCommand extends ModeratorCommand
{
    protected AdminCommand(Vortex vortex)
    {
        super(vortex, Permission.MANAGE_SERVER);
    }

    @Override
    public boolean isAllowed(SlashCommandInteractionEvent event)
    {
        return event.getMember().hasPermission(Permission.MANAGE_SERVER);
    }
}
