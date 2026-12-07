import java.io.BufferedWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
class BankOperationException extends Exception {
    public BankOperationException(String message) { super(message); }
}
class AccountNotFoundException extends BankOperationException {
    public AccountNotFoundException(String accountNumber) {
        super("Account not found: " + accountNumber);
    }
}
class InsufficientFundsException extends BankOperationException {
    public InsufficientFundsException(String accountNumber, BigDecimal requested, BigDecimal available) {
        super(String.format("Insufficient funds in %s. Requested: %s, Permitted: %s",
                accountNumber, requested.toPlainString(), available.toPlainString()));
    }
}
class InvalidAmountException extends BankOperationException {
    public InvalidAmountException(String message) { super(message); }
}
enum TransactionType { DEPOSIT, WITHDRAWAL, TRANSFER_IN, TRANSFER_OUT, INTEREST_CREDIT }
final class Transaction {
    private final String id = "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    private final LocalDateTime timestamp = LocalDateTime.now();
    private final TransactionType type;
    private final BigDecimal amount;
    private final BigDecimal postBalance;
    private final String description;
    public Transaction(TransactionType type, BigDecimal amount, BigDecimal postBalance, String description) {
        this.type = type;
        this.amount = amount;
        this.postBalance = postBalance;
        this.description = description;
    }
    public String getId() { return id; }
    public TransactionType getType() { return type; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getPostBalance() { return postBalance; }
    public String getDescription() { return description; }
    public String getFormattedTimestamp() {
        return timestamp.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }
}
abstract class Account {
    private final String accountNumber;
    private final String holderName;
    private BigDecimal balance;
    private final List<Transaction> history = new ArrayList<>();
    protected Account(String accountNumber, String holderName, BigDecimal initialDeposit) throws InvalidAmountException {
        validatePositive(initialDeposit, "Initial deposit");
        this.accountNumber = accountNumber;
        this.holderName = holderName;
        this.balance = scale(initialDeposit);
        record(TransactionType.DEPOSIT, this.balance, "Opening deposit");
    }
    public synchronized void deposit(BigDecimal amount, String desc) throws InvalidAmountException {
        validatePositive(amount, "Deposit amount");
        BigDecimal scaled = scale(amount);
        balance = balance.add(scaled);
        record(TransactionType.DEPOSIT, scaled, desc);
    }

    public synchronized void withdraw(BigDecimal amount, String desc)
            throws InvalidAmountException, InsufficientFundsException {
        validatePositive(amount, "Withdrawal amount");
        BigDecimal scaled = scale(amount);
        validateWithdrawalRules(scaled);
        balance = balance.subtract(scaled);
        record(TransactionType.WITHDRAWAL, scaled, desc);
    }

    public synchronized void debitTransfer(BigDecimal amount, String targetAcc) throws InsufficientFundsException {
        BigDecimal scaled = scale(amount);
        validateWithdrawalRules(scaled);
        balance = balance.subtract(scaled);
        record(TransactionType.TRANSFER_OUT, scaled, "Transfer to " + targetAcc);
    }

    public synchronized void creditTransfer(BigDecimal amount, String sourceAcc) {
        BigDecimal scaled = scale(amount);
        balance = balance.add(scaled);
        record(TransactionType.TRANSFER_IN, scaled, "Transfer from " + sourceAcc);
    }

    protected synchronized void creditInterest(BigDecimal interest, String desc) {
        BigDecimal scaled = scale(interest);
        if (scaled.compareTo(BigDecimal.ZERO) > 0) {
            balance = balance.add(scaled);
            record(TransactionType.INTEREST_CREDIT, scaled, desc);
        }
    }

    protected void record(TransactionType type, BigDecimal amount, String desc) {
        history.add(new Transaction(type, amount, balance, desc));
    }

    protected void validatePositive(BigDecimal val, String label) throws InvalidAmountException {
        if (val == null || val.compareTo(BigDecimal.ZERO) <= 0)
            throw new InvalidAmountException(label + " must be greater than zero.");
    }

    protected BigDecimal scale(BigDecimal val) { return val.setScale(2, RoundingMode.HALF_EVEN); }

    protected abstract void validateWithdrawalRules(BigDecimal amount) throws InsufficientFundsException;
    public abstract void applyMonthlyInterest();
    public abstract String getAccountType();

    public String getAccountNumber() { return accountNumber; }
    public String getHolderName() { return holderName; }
    public synchronized BigDecimal getBalance() { return balance; }
    public synchronized List<Transaction> getHistory() { return Collections.unmodifiableList(new ArrayList<>(history)); }
}

class SavingsAccount extends Account {
    private static final BigDecimal MIN_BALANCE = new BigDecimal("500.00");
    private static final BigDecimal APR = new BigDecimal("0.045");

    public SavingsAccount(String accNo, String holder, BigDecimal deposit) throws InvalidAmountException {
        super(accNo, holder, deposit);
        if (scale(deposit).compareTo(MIN_BALANCE) < 0)
            throw new InvalidAmountException("Savings requires minimum deposit of " + MIN_BALANCE);
    }

    @Override
    protected void validateWithdrawalRules(BigDecimal amount) throws InsufficientFundsException {
        BigDecimal permitted = getBalance().subtract(MIN_BALANCE).max(BigDecimal.ZERO);
        if (amount.compareTo(permitted) > 0)
            throw new InsufficientFundsException(getAccountNumber(), amount, permitted);
    }

    @Override
    public synchronized void applyMonthlyInterest() {
        BigDecimal monthlyRate = APR.divide(new BigDecimal("12"), 8, RoundingMode.HALF_EVEN);
        creditInterest(getBalance().multiply(monthlyRate), "Monthly interest (4.5% APR)");
    }

    @Override
    public String getAccountType() { return "SAVINGS"; }
}

class CheckingAccount extends Account {
    private final BigDecimal overdraftLimit;

    public CheckingAccount(String accNo, String holder, BigDecimal deposit, BigDecimal overdraft)
            throws InvalidAmountException {
        super(accNo, holder, deposit);
        if (overdraft == null || overdraft.compareTo(BigDecimal.ZERO) < 0)
            throw new InvalidAmountException("Overdraft limit cannot be negative.");
        this.overdraftLimit = scale(overdraft);
    }

    @Override
    protected void validateWithdrawalRules(BigDecimal amount) throws InsufficientFundsException {
        BigDecimal permitted = getBalance().add(overdraftLimit);
        if (amount.compareTo(permitted) > 0)
            throw new InsufficientFundsException(getAccountNumber(), amount, permitted);
    }

    @Override
    public void applyMonthlyInterest() {}

    @Override
    public String getAccountType() { return "CHECKING"; }
}

// --- STATEMENT EXPORTER ---
final class StatementExporter {
    public static void exportCsv(Account acc, Path path) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(path)) {
            w.write("TransactionID,Timestamp,Type,Amount,PostBalance,Description\n");
            for (Transaction t : acc.getHistory()) {
                w.write(String.format("%s,%s,%s,%s,%s,\"%s\"%n",
                        t.getId(), t.getFormattedTimestamp(), t.getType(),
                        t.getAmount(), t.getPostBalance(), t.getDescription()));
            }
        }
    }

    public static void exportText(Account acc, Path path) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(path)) {
            w.write(String.format("=== STATEMENT: %s (%s) | Holder: %s | Closing: $%s ===%n",
                    acc.getAccountNumber(), acc.getAccountType(), acc.getHolderName(), acc.getBalance()));
            w.write(String.format("%-13s | %-19s | %-15s | %10s | %10s | %s%n",
                    "TXN ID", "TIMESTAMP", "TYPE", "AMOUNT", "BALANCE", "DESCRIPTION"));
            w.write("-".repeat(90) + "\n");
            for (Transaction t : acc.getHistory()) {
                w.write(String.format("%-13s | %-19s | %-15s | %10s | %10s | %s%n",
                        t.getId(), t.getFormattedTimestamp(), t.getType(),
                        t.getAmount(), t.getPostBalance(), t.getDescription()));
            }
        }
    }
}