/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.locks;

import net.openhft.chronicle.algo.bytes.Access;

/**
 * Interface representing a read-write lock strategy with wait registration capabilities.
 * <p>
 * This interface extends {@link ReadWriteLockingStrategy}, adding methods to register and
 * deregister waits, and to manage write locks with wait deregistration.
 */
public interface ReadWriteWithWaitsLockingStrategy extends ReadWriteLockingStrategy {

    /**
     * Registers a writer wait at the specified offset. A successful
     * {@link #tryWriteLockAndDeregisterWait} or {@link #tryUpgradeReadToWriteLockAndDeregisterWait}
     * consumes one registration. Call {@link #deregisterWait} when abandoning the attempt.
     * An outstanding registration can keep new readers from acquiring the lock.
     *
     * @param access the access object used to manipulate the lock state
     * @param t      the target object
     * @param offset the offset at which to register the wait
     * @param <T>    the type of the target object
     */
    <T> void registerWait(Access<T> access, T t, long offset);

    /**
     * Deregisters a wait at the specified offset.
     *
     * @param access the access object used to manipulate the lock state
     * @param t      the target object
     * @param offset the offset at which to deregister the wait
     * @param <T>    the type of the target object
     */
    <T> void deregisterWait(Access<T> access, T t, long offset);

    /**
     * Attempts to acquire a write lock and deregister the wait at the specified offset.
     *
     * @param access the access object used to manipulate the lock state
     * @param t      the target object
     * @param offset the offset at which to attempt the write lock acquisition and wait deregistration
     * @param <T>    the type of the target object
     * @return {@code true} if the write lock was successfully acquired and the wait deregistered,
     * {@code false} if the attempt failed and the wait remains registered
     */
    <T> boolean tryWriteLockAndDeregisterWait(Access<T> access, T t, long offset);

    /**
     * Attempts to upgrade a read lock to a write lock and deregister the wait at the specified offset.
     *
     * @param access the access object used to manipulate the lock state
     * @param t      the target object
     * @param offset the offset at which to attempt the lock upgrade and wait deregistration
     * @param <T>    the type of the target object
     * @return {@code true} if the lock was successfully upgraded and the wait deregistered,
     * {@code false} if the attempt failed and the wait remains registered
     * @throws UnsupportedOperationException for {@link VanillaReadWriteWithWaitsLockingStrategy}, with the wait still registered
     */
    <T> boolean tryUpgradeReadToWriteLockAndDeregisterWait(
            Access<T> access, T t, long offset);

    /**
     * Resets the lock state while keeping the wait registrations.
     *
     * @param access the access object used to manipulate the lock state
     * @param t      the target object
     * @param offset the offset at which to reset the lock state
     * @param <T>    the type of the target object
     */
    <T> void resetKeepingWaits(Access<T> access, T t, long offset);

    /**
     * Returns the count of registered waits in the given state.
     *
     * @param state the lock state
     * @return the count of registered waits
     */
    int waitCount(long state);
}
