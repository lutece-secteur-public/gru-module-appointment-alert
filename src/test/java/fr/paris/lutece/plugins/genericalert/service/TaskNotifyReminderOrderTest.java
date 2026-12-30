/*
 * Copyright (c) 2002-2026, City of Paris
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

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.genericalert.business.ReminderAppointment;

/**
 * A reminder is sent when it comes after the last one recorded: closer to the appointment, or a higher rank for the same day
 */
public class TaskNotifyReminderOrderTest extends AbstractReminderTest
{
    private static final int UNKNOWN_RANK = 9;
    private static final int TWO_DAYS_IN_MINUTES = 2 * 24 * 60;

    /** The state after is the one before: only the rank stops a second sending */
    @Test
    public void testRemindersOfTheSameDayAreSentOnceEach( )
    {
        configure( newReminder( 2, _stateBooked ), newReminder( 1, _stateBooked ) );

        run( );
        run( );
        run( );

        assertEquals( List.of( "reminder 1", "reminder 2" ), sentSubjects( ) );
        assertEquals( 2, stored( ).getNotification( ) );
    }

    @Test
    public void testFurtherReminderIsNotSentAfterACloserOne( )
    {
        configure( newReminder( 1, _stateBooked ), threeDaysBefore( 2 ) );
        moveTo( newSlot( TWO_DAYS_IN_MINUTES + 5 ) );
        record( 1 );

        run( );

        assertEquals( List.of( ), sentSubjects( ) );
        assertEquals( 1, stored( ).getNotification( ) );
    }

    @Test
    public void testCloserReminderIsSentWhateverItsRank( )
    {
        configure( newReminder( 1, _stateBooked ), threeDaysBefore( 2 ) );
        record( 2 );

        run( );
        run( );

        assertEquals( List.of( "reminder 1" ), sentSubjects( ) );
        assertEquals( 1, stored( ).getNotification( ) );
    }

    @Test
    public void testReminderIsSentAfterAReminderThatIsNoLongerConfigured( )
    {
        configure( newReminder( 1, _stateBooked ) );
        record( UNKNOWN_RANK );

        run( );
        run( );

        assertEquals( List.of( "reminder 1" ), sentSubjects( ) );
    }

    /** Needs the version of plugin-appointment that forgets the reminder with the former date */
    @Test
    public void testReminderIsSentAgainForTheNewDate( )
    {
        configure( newReminder( 1, _stateBooked ) );
        run( );

        moveTo( newSlot( 8 ) );
        run( );
        run( );

        assertEquals( List.of( "reminder 1", "reminder 1" ), sentSubjects( ), "one for each date" );
    }

    private ReminderAppointment threeDaysBefore( int nRank )
    {
        ReminderAppointment reminder = newReminder( nRank, _stateBooked );
        reminder.setTimeToAlert( 3 );
        return reminder;
    }

    private void record( int nRank )
    {
        assertTrue( AppointmentService.updateNotification( _nIdAppointment, stored( ).getNotification( ), nRank ) );
    }

    private void moveTo( Slot slot )
    {
        AppointmentDTO appointment = AppointmentService.buildAppointmentDTOFromIdAppointment( _nIdAppointment );
        appointment.setSlot( new ArrayList<>( List.of( slot ) ) );
        AppointmentService.saveAppointment( appointment );
        assertEquals( slot.getIdSlot( ), stored( ).getListAppointmentSlot( ).get( 0 ).getIdSlot( ) );
    }
}
