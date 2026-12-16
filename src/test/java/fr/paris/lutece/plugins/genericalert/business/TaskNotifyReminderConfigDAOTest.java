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
package fr.paris.lutece.plugins.genericalert.business;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.test.LuteceTestCase;

/**
 * The reminders of a form are created, read in rank order and removed by rank : the queries on the rank column must run on every
 * database (the backquoted `rank` of the former queries was refused by PostgreSQL and HSQLDB).
 */
public class TaskNotifyReminderConfigDAOTest extends LuteceTestCase
{
    private static final int ID_TASK = 999990;
    private static final int ID_FORM = 999991;

    @AfterEach
    public void cleanUp( )
    {
        TaskNotifyReminderConfigHome.removeAppointmentReminder( ID_TASK, ID_FORM, 0, true );
        TaskNotifyReminderConfigHome.remove( ID_TASK );
    }

    private static ReminderAppointment reminder( int nRank )
    {
        ReminderAppointment reminder = new ReminderAppointment( );
        reminder.setIdTask( ID_TASK );
        reminder.setIdForm( ID_FORM );
        reminder.setRank( nRank );
        reminder.setTimeToAlert( 24 * nRank );
        reminder.setEmailNotify( true );
        reminder.setSmsNotify( false );
        reminder.setEmailAlertMessage( "message " + nRank );
        reminder.setSmsAlertMessage( "" );
        reminder.setAlertSubject( "subject " + nRank );
        reminder.setIdStateAfter( -1 );
        return reminder;
    }

    @Test
    public void testRemindersAreReadInRankOrderAndRemovedByRank( )
    {
        TaskNotifyReminderConfig config = new TaskNotifyReminderConfig( );
        config.setIdTask( ID_TASK );
        config.setIdForm( ID_FORM );
        config.setNbAlerts( 2 );
        List<ReminderAppointment> listReminders = new ArrayList<>( );
        listReminders.add( reminder( 2 ) );
        listReminders.add( reminder( 1 ) );
        config.setListReminderAppointment( listReminders );
        TaskNotifyReminderConfigHome.create( config );

        List<ReminderAppointment> listLoaded = TaskNotifyReminderConfigHome.loadListReminderAppointment( ID_TASK, ID_FORM );
        assertEquals( 2, listLoaded.size( ) );
        assertEquals( 1, listLoaded.get( 0 ).getRank( ) );
        assertEquals( 2, listLoaded.get( 1 ).getRank( ) );
        assertEquals( "subject 2", listLoaded.get( 1 ).getAlertSubject( ) );

        TaskNotifyReminderConfigHome.removeAppointmentReminder( ID_TASK, ID_FORM, 2, false );
        listLoaded = TaskNotifyReminderConfigHome.loadListReminderAppointment( ID_TASK, ID_FORM );
        assertEquals( 1, listLoaded.size( ) );
        assertEquals( 1, listLoaded.get( 0 ).getRank( ) );
    }
}
