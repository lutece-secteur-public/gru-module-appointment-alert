/*
 * Copyright (c) 2002-2021, City of Paris
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 *  1. Redistributions of source code must retain the above copyright notice
 *     and the following disclaimer.
 *
 *  2. Redistributions in binary form must reproduce the above copyright notice
 *     and the following disclaimer in the documentation and/or other materials
 *     provided with the distribution.
 *
 *  3. Neither the name of 'Mairie de Paris' nor 'Lutece' nor the names of its
 *     contributors may be used to endorse or promote products derived from
 *     this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * License 1.0
 */
package fr.paris.lutece.plugins.genericalert.service;

/**
 * Counts of the reminders of one run of the daemon
 */
public class ReminderResult
{
    private int _nSentByEmail;
    private int _nSentBySms;
    private int _nSkipped;
    private int _nFailed;

    void sentByEmail( )
    {
        _nSentByEmail++;
    }

    void sentBySms( )
    {
        _nSentBySms++;
    }

    void skipped( )
    {
        _nSkipped++;
    }

    void failed( )
    {
        _nFailed++;
    }

    /**
     * @return the number of reminders sent by e-mail
     */
    public int getSentByEmail( )
    {
        return _nSentByEmail;
    }

    /**
     * @return the number of reminders sent by SMS
     */
    public int getSentBySms( )
    {
        return _nSentBySms;
    }

    /**
     * @return the number of reminders not sent because the user has no address or no valid phone number
     */
    public int getSkipped( )
    {
        return _nSkipped;
    }

    /**
     * @return the number of reminders whose sending or recording failed
     */
    public int getFailed( )
    {
        return _nFailed;
    }
}
