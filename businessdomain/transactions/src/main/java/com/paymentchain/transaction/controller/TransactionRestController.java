/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package com.paymentchain.transaction.controller;

import com.paymentchain.transaction.entities.Status;
import com.paymentchain.transaction.entities.Transaction;
import com.paymentchain.transaction.respository.TransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 *
 * @author JGonzalez
 */
@RestController
@RequestMapping("/transaction")
public class TransactionRestController {

    @Autowired
    TransactionRepository transactionRepository;

    @GetMapping()
    public ResponseEntity<?> list() {
        List<Transaction> transactions = transactionRepository.findAll();
        Map<String, Double> balances = calculateBalances(transactions);
        Map<String, Object> response = new HashMap<>();
        response.put("transactions", transactions);
        response.put("balances", balances);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Transaction> get(@PathVariable(name = "id") long id) {
        return transactionRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/customer/transactions")
    public ResponseEntity<?> getByAccountIban(@RequestParam(name = "accountIban") String accountIban) {
        List<Transaction> transactions = transactionRepository.findByAccountIban(accountIban);
        double balance = transactions.stream()
                .mapToDouble(t -> t.getFee() > 0 ? t.getAmount() - t.getFee() : t.getAmount())
                .sum();
        Map<String, Object> response = new HashMap<>();
        response.put("transactions", transactions);
        response.put("balance", balance);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/transactions")
    public ResponseEntity<List<Transaction>> getByIbanAccount(@RequestParam(name = "ibanAccount") String ibanAccount) {
        return ResponseEntity.ok(transactionRepository.findByAccountIban(ibanAccount));
    }

    @PostMapping
    public ResponseEntity<?> post(@RequestBody Transaction input) {
        if (input.getAmount() == 0) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body("El monto de la transaccion no puede ser 0");
        }
        applyBusinessRules(input);
        Transaction save = transactionRepository.save(input);
        return ResponseEntity.ok(save);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> put(@PathVariable(name = "id") long id, @RequestBody Transaction input) {
        Optional<Transaction> findById = transactionRepository.findById(id);
        if (findById.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        if (input.getAmount() == 0) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body("El monto de la transaccion no puede ser 0");
        }
        Transaction find = findById.get();
        find.setReference(input.getReference());
        find.setAccountIban(input.getAccountIban());
        find.setDate(input.getDate());
        find.setAmount(input.getAmount());
        find.setFee(input.getFee());
        find.setDescription(input.getDescription());
        find.setStatus(input.getStatus());
        find.setChannel(input.getChannel());
        applyBusinessRules(find);
        Transaction save = transactionRepository.save(find);
        return ResponseEntity.ok(save);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable(name = "id") long id) {
        Optional<Transaction> findById = transactionRepository.findById(id);
        if (findById.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        transactionRepository.delete(findById.get());
        return ResponseEntity.ok().build();
    }

    private void applyBusinessRules(Transaction transaction) {
        if (transaction.getFee() > 0) {
            transaction.setAmount(transaction.getAmount() - transaction.getFee());
        }
        if (transaction.getDate() != null && transaction.getDate().isAfter(LocalDateTime.now())) {
            transaction.setStatus(Status.PENDIENTE);
        } else {
            transaction.setStatus(Status.LIQUIDADA);
        }
    }

    private Map<String, Double> calculateBalances(List<Transaction> transactions) {
        return transactions.stream()
                .collect(Collectors.groupingBy(
                        Transaction::getAccountIban,
                        Collectors.summingDouble(t -> t.getFee() > 0 ? t.getAmount() - t.getFee() : t.getAmount())
                ));
    }
}
