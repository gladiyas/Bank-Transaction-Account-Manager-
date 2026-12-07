import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;

public class Main {
    public static void main(String[] args) {
        BankController bank = new BankController();

        try {
            bank.openSavings("SAV-1001", "Alice Vance", new BigDecimal("2500.00"));
            bank.openChecking("CHK-2001", "Bob Sterling", new BigDecimal("800.00"), new BigDecimal("300.00"));

            bank.deposit("SAV-1001", new BigDecimal("500.00"), "Payroll deposit");
            bank.withdraw("CHK-2001", new BigDecimal("950.00"), "Rent payment (uses overdraft)");
            bank.transfer("SAV-1001", "CHK-2001", new BigDecimal("400.00"));
            bank.applyMonthlyInterestAll();
            System.out.println("[OK] Core operations completed.");

            // Exception handling tests
            try {
                bank.withdraw("SAV-1001", new BigDecimal("2300.00"), "Breach minimum balance");
            } catch (BankOperationException e) {
                System.out.println("[HANDLED] " + e.getMessage());
            }

            try {
                bank.transfer("SAV-1001", "SAV-9999", new BigDecimal("100.00"));
            } catch (BankOperationException e) {
                System.out.println("[HANDLED] " + e.getMessage());
            }

            // Export statements
            StatementExporter.exportText(bank.getAccount("SAV-1001"), Path.of("SAV-1001_statement.txt"));
            StatementExporter.exportCsv(bank.getAccount("SAV-1001"), Path.of("SAV-1001_statement.csv"));
            StatementExporter.exportText(bank.getAccount("CHK-2001"), Path.of("CHK-2001_statement.txt"));
            System.out.println("[OK] Statements exported.");

        } catch (BankOperationException | IOException e) {
            System.err.println("[ERROR] " + e.getMessage());
        }
    }
}