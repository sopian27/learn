package dev.stockrace;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@ExtendWith(OutputCaptureExtension.class)
class RetryExhaustedTest {

    @Test
    void logsAndRethrowsAfterTwentyConflicts(CapturedOutput output) {
        var repository = mock(ProductRepository.class);
        var transactions = mock(PlatformTransactionManager.class);
        when(repository.existsById(1L)).thenReturn(true);
        when(repository.findById(1L)).thenAnswer(call -> Optional.of(new Product(1L, 100)));
        doThrow(new OptimisticLockingFailureException("conflict")).when(transactions).commit(any());
        var service = new ProductService(repository, transactions, mock(JdbcTemplate.class));

        assertThrows(OptimisticLockingFailureException.class, () -> service.purchaseOptimisticProduct(1, "k", 1));

        verify(transactions, times(20)).commit(any());
        assertTrue(output.getOut().contains("optimistic retries exhausted: productId=1 attempts=20"));
    }
}
