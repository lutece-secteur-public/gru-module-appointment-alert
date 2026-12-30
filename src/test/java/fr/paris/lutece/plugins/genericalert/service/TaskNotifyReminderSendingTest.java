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

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHome;
import fr.paris.lutece.plugins.appointment.service.AppointmentResponseService;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.genericalert.business.ReminderAppointment;
import fr.paris.lutece.plugins.genericattributes.business.Entry;
import fr.paris.lutece.plugins.genericattributes.business.EntryHome;
import fr.paris.lutece.plugins.genericattributes.business.EntryType;
import fr.paris.lutece.plugins.genericattributes.business.EntryTypeHome;
import fr.paris.lutece.plugins.genericattributes.business.Response;
import fr.paris.lutece.plugins.genericattributes.business.ResponseHome;

/**
 * A reminder is recorded before it is sent, sent once, and the state of the appointment is changed afterwards
 */
public class TaskNotifyReminderSendingTest extends AbstractReminderTest
{
    private static final String PHONE_TITLE = "Phone";

    private final List<LogEvent> _listErrors = new CopyOnWriteArrayList<>( );
    private AbstractAppender _appender;
    private Entry _entryPhone;

    @BeforeEach
    public void listenToTheLog( )
    {
        // the instance of the class is shared by its tests
        _listErrors.clear( );
        _appender = new AbstractAppender( "TaskNotifyReminderSendingTest", null, null, true, Property.EMPTY_ARRAY )
        {
            @Override
            public void append( LogEvent event )
            {
                if ( event.getLevel( ).isMoreSpecificThan( Level.ERROR ) )
                {
                    _listErrors.add( event.toImmutable( ) );
                }
            }
        };
        _appender.start( );
        ( (Logger) LogManager.getLogger( TaskNotifyReminder.class ) ).addAppender( _appender );
    }

    @AfterEach
    public void leaveTheLog( )
    {
        ( (Logger) LogManager.getLogger( TaskNotifyReminder.class ) ).removeAppender( _appender );
        if ( _entryPhone != null )
        {
            AppointmentResponseService.removeResponsesByIdAppointment( _nIdAppointment );
            EntryHome.remove( _entryPhone.getIdEntry( ) );
            _entryPhone = null;
        }
    }

    @Test
    public void testSentOnceThenStateThenOneEvent( ) throws InterruptedException
    {
        configure( newReminder( 1, _stateReminded ) );
        // an event sent before the change of the state is received during this delay, and reads the former state
        ReminderTestBeans.StateStore._lDelay = ReminderTestBeans.EVENT_MILLIS;

        ReminderResult result = run( );
        Thread.sleep( ReminderTestBeans.EVENT_MILLIS );

        assertEquals( 1, result.getSentByEmail( ) );
        assertEquals( 0, result.getFailed( ) );
        assertEquals( List.of( "reminder 1" ), sentSubjects( ) );
        assertEquals( "Hello Jean", ReminderTestBeans.MailQueue.SENT.get( 0 ).getMessage( ) );
        assertEquals( 1, stored( ).getNotification( ) );
        assertEquals( _stateReminded.getId( ), currentState( ) );
        assertEquals( List.of( _stateReminded.getId( ) ), ReminderTestBeans.Observer.STATES, "one event, which reads the new state" );
        assertErrors( );
    }

    @Test
    public void testNotSentWhenItCannotBeRecorded( ) throws InterruptedException
    {
        configure( newReminder( 1, _stateReminded ) );
        ReminderTestBeans.AppointmentStore._bFailWrite = true;

        ReminderResult result = run( );
        Thread.sleep( ReminderTestBeans.EVENT_MILLIS );

        assertEquals( List.of( ), sentSubjects( ) );
        assertEquals( 1, result.getFailed( ) );
        assertEquals( _stateBooked.getId( ), currentState( ) );
        assertEquals( List.of( ), ReminderTestBeans.Observer.STATES );
        assertErrors( "The reminder 1 of the appointment " + _nIdAppointment
                + " could not be recorded: it is not sent, new try at the next run while the appointment is in the period of the reminder" );

        ReminderTestBeans.AppointmentStore._bFailWrite = false;
        run( );
        assertEquals( List.of( "reminder 1" ), sentSubjects( ), "sent at the next run" );
    }

    @Test
    public void testRecordRemovedWhenNothingIsSent( ) throws InterruptedException
    {
        configure( newReminder( 1, _stateReminded ) );
        ReminderTestBeans.MailQueue._bFail = true;

        ReminderResult result = run( );
        Thread.sleep( ReminderTestBeans.EVENT_MILLIS );

        assertEquals( 1, result.getFailed( ) );
        assertEquals( 0, result.getSentByEmail( ) );
        assertEquals( 0, stored( ).getNotification( ) );
        assertEquals( _stateBooked.getId( ), currentState( ) );
        assertEquals( List.of( ), ReminderTestBeans.Observer.STATES, "no event for a reminder that is not sent" );

        ReminderTestBeans.MailQueue._bFail = false;
        assertEquals( 1, run( ).getSentByEmail( ) );
        assertEquals( List.of( "reminder 1" ), sentSubjects( ), "sent at the next run" );
        assertEquals( 1, stored( ).getNotification( ) );
    }

    @Test
    public void testRecordThatCannotBeRemoved( )
    {
        configure( newReminder( 1, _stateReminded ) );
        ReminderTestBeans.MailQueue._bFail = true;
        ReminderTestBeans.AppointmentStore._bFailRemoval = true;

        ReminderResult result = run( );

        assertEquals( 1, result.getFailed( ), "one failure for one reminder" );
        assertEquals( 2, _listErrors.size( ) );
        assertEquals( "The reminder 1 of the appointment " + _nIdAppointment + " was not sent and its record could not be removed: it will not be sent",
                _listErrors.get( 1 ).getMessage( ).getFormattedMessage( ) );
        assertNothingPersonal( );
    }

    @Test
    public void testAppointmentCancelledBeforeTheRecord( )
    {
        configure( newReminder( 1, _stateReminded ) );
        ReminderTestBeans.AppointmentStore._afterStoredRead = ( ) -> {
            Appointment appointment = stored( );
            appointment.setIsCancelled( true );
            AppointmentService.updateAppointment( appointment );
        };

        ReminderResult result = run( );

        assertTrue( stored( ).getIsCancelled( ), "still cancelled" );
        Slot slot = SlotHome.findByPrimaryKey( _slot.getIdSlot( ) );
        assertEquals( 3, slot.getNbRemainingPlaces( ), "the place given back stays free" );
        assertEquals( 0, slot.getNbPlacesTaken( ) );
        assertEquals( List.of( ), sentSubjects( ) );
        assertEquals( 0, result.getFailed( ) );
        assertEquals( _stateBooked.getId( ), currentState( ) );
        assertErrors( );
    }

    @Test
    public void testTwoRunsAtTheSameTimeSendOneMessage( ) throws Exception
    {
        configure( newReminder( 1, _stateReminded ) );
        CyclicBarrier barrier = new CyclicBarrier( 2 );
        // both runs have read the appointment before one of them records the reminder
        ReminderTestBeans.AppointmentStore._afterStoredRead = ( ) -> {
            try
            {
                barrier.await( 20, TimeUnit.SECONDS );
            }
            catch( Exception e )
            {
                throw new IllegalStateException( e );
            }
        };
        ExecutorService executor = Executors.newFixedThreadPool( 2 );
        try
        {
            Callable<ReminderResult> run = this::run;
            for ( Future<ReminderResult> future : executor.invokeAll( List.of( run, run ) ) )
            {
                assertEquals( 0, future.get( ).getFailed( ) );
            }
        }
        finally
        {
            executor.shutdown( );
        }

        assertEquals( List.of( "reminder 1" ), sentSubjects( ) );
        assertEquals( 1, stored( ).getNotification( ) );
        assertErrors( );
    }

    @Test
    public void testNothingRecordedWhenTheTextCannotBeBuilt( )
    {
        configure( newReminder( 1, _stateReminded ) );
        ReminderTestBeans.UserStore._bWithoutName = true;

        assertThrows( RuntimeException.class, this::run );

        assertEquals( List.of( ), sentSubjects( ) );
        assertEquals( 0, stored( ).getNotification( ) );
        assertEquals( _stateBooked.getId( ), currentState( ) );
    }

    @Test
    public void testNotSentAgainWhenTheStateIsNotChanged( ) throws InterruptedException
    {
        configure( newReminder( 1, _stateReminded ) );
        ReminderTestBeans.StateStore._bFail = true;

        ReminderResult result = run( );
        Thread.sleep( ReminderTestBeans.EVENT_MILLIS );

        assertEquals( 1, result.getSentByEmail( ) );
        assertEquals( 1, result.getFailed( ) );
        assertEquals( _stateBooked.getId( ), currentState( ) );
        assertEquals( List.of( _stateBooked.getId( ) ), ReminderTestBeans.Observer.STATES, "one event, even after a failure" );
        assertErrors( "The reminder 1 of the appointment " + _nIdAppointment
                + " was sent, but the state of the appointment was not changed: the reminder is not sent again" );

        assertEquals( 0, run( ).getSentByEmail( ) );
        assertEquals( List.of( "reminder 1" ), sentSubjects( ) );
    }

    @Test
    public void testNothingRecordedWithoutRecipient( )
    {
        ReminderAppointment reminder = newReminder( 1, _stateReminded );
        reminder.setEmailNotify( false );
        reminder.setSmsNotify( true );
        reminder.setNumberPhone( PHONE_TITLE );
        configure( reminder );

        ReminderResult result = run( );

        assertEquals( 1, result.getSkipped( ) );
        assertEquals( 0, stored( ).getNotification( ) );
        assertEquals( _stateBooked.getId( ), currentState( ) );
    }

    @Test
    public void testSmsThatFailsAfterTheEmailIsNotTriedAgain( )
    {
        answerPhoneNumber( "0612345678" );
        ReminderAppointment reminder = newReminder( 1, _stateReminded );
        reminder.setSmsNotify( true );
        reminder.setNumberPhone( PHONE_TITLE );
        reminder.setSmsAlertMessage( "SMS" );
        configure( reminder );
        ReminderTestBeans.MailQueue._bFailSms = true;

        ReminderResult result = run( );

        assertEquals( 1, result.getSentByEmail( ) );
        assertEquals( 0, result.getSentBySms( ) );
        assertEquals( 1, result.getFailed( ) );
        assertEquals( 1, stored( ).getNotification( ) );
        assertEquals( _stateReminded.getId( ), currentState( ) );
        assertNothingPersonal( );
    }

    @Test
    public void testEmailThatFailsBeforeTheSmsIsNotTriedAgain( )
    {
        answerPhoneNumber( "0612345678" );
        ReminderAppointment reminder = newReminder( 1, _stateBooked );
        reminder.setSmsNotify( true );
        reminder.setNumberPhone( PHONE_TITLE );
        reminder.setSmsAlertMessage( "SMS" );
        configure( reminder );
        ReminderTestBeans.MailQueue._bFailEmail = true;

        ReminderResult result = run( );

        assertEquals( 0, result.getSentByEmail( ) );
        assertEquals( 1, result.getSentBySms( ) );
        assertEquals( 1, result.getFailed( ) );
        assertEquals( 1, stored( ).getNotification( ) );
        assertNothingPersonal( );

        ReminderTestBeans.MailQueue._bFailEmail = false;
        assertEquals( 0, run( ).getSentByEmail( ) );
        assertEquals( 1, ReminderTestBeans.MailQueue.SENT.size( ), "the SMS only" );
    }

    private void answerPhoneNumber( String strPhoneNumber )
    {
        EntryType entryType = EntryTypeHome.getList( "appointment" ).stream( ).filter( type -> "appointment.entryTypePhone".equals( type.getBeanName( ) ) )
                .findFirst( ).orElseThrow( );
        _entryPhone = new Entry( );
        _entryPhone.setEntryType( entryType );
        _entryPhone.setIdResource( _form.getIdForm( ) );
        _entryPhone.setResourceType( "APPOINTMENT_FORM" );
        _entryPhone.setTitle( PHONE_TITLE );
        _entryPhone.setIdEntry( EntryHome.create( _entryPhone ) );
        Response response = new Response( );
        response.setEntry( _entryPhone );
        response.setResponseValue( strPhoneNumber );
        ResponseHome.create( response );
        AppointmentResponseService.insertAppointmentResponse( _nIdAppointment, response.getIdResponse( ) );
    }

    private void assertErrors( String... messages )
    {
        assertEquals( List.of( messages ), _listErrors.stream( ).map( event -> event.getMessage( ).getFormattedMessage( ) ).toList( ) );
        assertNothingPersonal( );
    }

    private void assertNothingPersonal( )
    {
        for ( LogEvent event : _listErrors )
        {
            String strLine = event.getMessage( ).getFormattedMessage( ) + ( event.getThrown( ) == null ? "" : event.getThrown( ).toString( ) );
            assertFalse( strLine.contains( EMAIL ) || strLine.contains( "0612345678" ) || strLine.contains( "canary" ), strLine );
        }
    }
}
