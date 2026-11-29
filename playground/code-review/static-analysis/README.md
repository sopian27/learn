# Static Analysis Demo (Lesson 8.2)

```
java -ea RefundAnalysisDemo.java
```

Yang diperhatikan: ketiga method `*Buggy` bisa di-compile dan "kelihatan jalan".

| Bug | Biasanya ditandai oleh |
|---|---|
| hasil `subtract` dibuang | SpotBugs (`RV_RETURN_VALUE_IGNORED`) |
| `status == "PAID"` | SpotBugs / PMD |
| `catch` kosong | PMD / Checkstyle (`EmptyCatchBlock`) |

Pemetaan di tabel belum dibuktikan dengan menjalankan tool-nya. Kalau PMD 7 terpasang:

```
pmd check -d . -R rulesets/java/quickstart.xml -f text
```
