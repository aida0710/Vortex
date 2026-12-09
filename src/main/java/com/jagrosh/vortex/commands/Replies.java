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
package com.jagrosh.vortex.commands;

import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.utils.FormatUtil;

/**
 * コマンドの応答の書式。
 */
public class Replies
{
    public static String success(String message)
    {
        return FormatUtil.filterEveryone(Constants.SUCCESS + " " + message);
    }
    
    public static String warning(String message)
    {
        return FormatUtil.filterEveryone(Constants.WARNING + " " + message);
    }
    
    public static String error(String message)
    {
        return FormatUtil.filterEveryone(Constants.ERROR + " " + message);
    }
}
