package io.github.dmitriyiliyov.oncebox.aop;

import org.springframework.beans.factory.SmartInitializingSingleton;

public class OutboxPublishCheck implements SmartInitializingSingleton {

    @Override
    public void afterSingletonsInstantiated() {

    }
}
