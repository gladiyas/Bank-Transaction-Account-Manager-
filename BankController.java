import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
public class BankController {
    private final Map<String, Account> accounts = new ConcurrentHashMap<>();
    public void openSavings(String accNo, String holder, BigDecimal deposit) throws InvalidAmountException {
        if (accounts.containsKey(accNo)) throw new InvalidAmountException("Duplicate account: " + accNo);
        accounts.put(accNo, new SavingsAccount(accNo, holder, deposit));
    }
    public void openChecking(String accNo, String holder, BigDecimal deposit, BigDecimal overdraft)
            throws InvalidAmountException {
        if (accounts.containsKey(accNo)) throw new InvalidAmountException("Duplicate account: " + accNo);
        accounts.put(accNo, new CheckingAccount(accNo, holder, deposit, overdraft));
    }
    public Account getAccount(String accNo) throws AccountNotFoundException {
        Account acc = accounts.get(accNo);
        if (acc == null) throw new AccountNotFoundException(accNo);
        return acc;
    }
    public void deposit(String accNo, BigDecimal amount, String desc)
            throws AccountNotFoundException, InvalidAmountException {
        getAccount(accNo).deposit(amount, desc);
    }
    public void withdraw(String accNo, BigDecimal amount, String desc)
            throws AccountNotFoundException, InvalidAmountException, InsufficientFundsException {
        getAccount(accNo).withdraw(amount, desc);
    }
    public void transfer(String fromAcc, String toAcc, BigDecimal amount)
            throws AccountNotFoundException, InvalidAmountException, InsufficientFundsException {
        if (fromAcc.equals(toAcc)) throw new InvalidAmountException("Cannot transfer to same account.");
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0)
            throw new InvalidAmountException("Transfer amount must be positive.");
        Account source = getAccount(fromAcc);
        Account target = getAccount(toAcc);
        Account first = fromAcc.compareTo(toAcc) < 0 ? source : target;
        Account second = first == source ? target : source;
        synchronized (first) {
            synchronized (second) {
                source.debitTransfer(amount, toAcc);
                target.creditTransfer(amount, fromAcc);
            }
        }
    }
    public void applyMonthlyInterestAll() {
        accounts.values().forEach(Account::applyMonthlyInterest);
    }
}
