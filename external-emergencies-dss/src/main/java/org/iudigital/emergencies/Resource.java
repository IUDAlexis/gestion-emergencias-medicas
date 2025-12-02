
package org.iudigital.emergencies;

import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.TimeUnit;

public class Resource {

    private final int id;
    private final ResourceType type;
    private final String name;
    private final AtomicReference<ResourceStatus> status = new AtomicReference<>(ResourceStatus.AVAILABLE);
    private final ReentrantLock lock = new ReentrantLock();

    public Resource(int id, ResourceType type, String name) {
        this.id = id;
        this.type = type;
        this.name = name;
    }

    
    public int getId() {
        return id;
    }

    
    public ResourceType getType() {
        return type;
    }

    
    public String getName() {
        return name;
    }

    
    public ResourceStatus getStatus() {
        return status.get();
    }

    public void setStatus(ResourceStatus newStatus) {
        status.set(newStatus);
    }

    public boolean trySetStatus(ResourceStatus expectedStatus, ResourceStatus newStatus) {
        return status.compareAndSet(expectedStatus, newStatus);
    }

    public void lock() {
        lock.lock();
    }

    public void unlock() {
        if (lock.isHeldByCurrentThread()) lock.unlock();
    }

    public boolean tryLock(long timeoutMs) {
        try {
            return lock.tryLock(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override
    public String toString() {
        return "Resource{" +
                "id=" + id +
                ", type=" + type +
                ", name='" + name + '\'' +
                ", status=" + status +
                '}';
    }
}

