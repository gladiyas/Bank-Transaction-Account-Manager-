# Bank-Transaction-Account-Manager
An object-oriented Java 17+ banking application demonstrating strict encapsulation, `BigDecimal` currency precision, custom checked exception hierarchies, atomic inter-account transfers, and chronological statement exports.

## Project Structure

```text
Task2_Bank/
├── README.md
├── SAV-1001_statement.txt
├── SAV-1001_statement.csv
├── CHK-2001_statement.txt
└── src/
    ├── BankModels.java       # Custom exceptions, Account models, Transaction records, StatementExporter
    ├── BankController.java   # Account registry, validation orchestration, atomic transfer logic
    └── Main.java             # Application entry point and verification test suite
