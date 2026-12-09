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
package com.jagrosh.vortex.automod;

/**
 * 期限を過ぎると読み取りで例外を投げる文字列。
 * 正規表現の照合は途中で止める手段を持たないので、照合が文字を読むたびに期限を確かめて打ち切る。
 */
public class DeadlineCharSequence implements CharSequence
{
    private final CharSequence text;
    private final long deadlineNanos;
    
    /**
     * @param deadlineNanos {@link System#nanoTime()} で表した期限
     */
    public DeadlineCharSequence(CharSequence text, long deadlineNanos)
    {
        this.text = text;
        this.deadlineNanos = deadlineNanos;
    }

    @Override
    public char charAt(int index)
    {
        if(System.nanoTime() > deadlineNanos)
            throw new DeadlineExceededException();
        return text.charAt(index);
    }

    @Override
    public int length()
    {
        return text.length();
    }

    @Override
    public CharSequence subSequence(int start, int end)
    {
        return new DeadlineCharSequence(text.subSequence(start, end), deadlineNanos);
    }

    @Override
    public String toString()
    {
        return text.toString();
    }
    
    public static class DeadlineExceededException extends RuntimeException {}
}
