# Feedback yang mendidik (Code Review, Lesson 7.2)

```
java Demo.java
```

Yang perlu dilihat:

- Skenario 1 dan 2 hasilnya sama: order `PAID`, ledger kosong. Menambah log tidak memperbaiki apa pun.
- Skenario 3: callback gagal dan order tetap `PENDING`.
- Skenario 4: dikirim ulang dua kali, ledger tetap satu entri.

Asumsi demo: payment provider mengirim ulang callback yang gagal, dan penulisan ledger idempotent.
