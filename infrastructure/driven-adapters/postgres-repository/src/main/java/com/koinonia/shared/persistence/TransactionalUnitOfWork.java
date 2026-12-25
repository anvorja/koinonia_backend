package com.koinonia.shared.persistence;

import com.koinonia.shared.UnitOfWork;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class TransactionalUnitOfWork implements UnitOfWork {
    private final TransactionTemplate transaction;

    TransactionalUnitOfWork(PlatformTransactionManager transactions) {
        this.transaction = new TransactionTemplate(transactions);
    }

    @Override
    public <T> T run(Supplier<T> work) {
        return transaction.execute(status -> work.get());
    }
}
