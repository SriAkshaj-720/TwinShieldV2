package com.twinshield.service;
import com.twinshield.dto.*;
import java.util.List;

public interface TransactionService {
    TransactionResponseDTO processTransaction(TransactionRequestDTO request);
    List<TransactionResponseDTO> getAllTransactions();
    List<TransactionResponseDTO> getTransactionsByUser(Long userId);
    List<AlertDTO> getAlerts();
}
