# Drainage repair loop model

1. Begin with the existing resolved drainage and fixed-downstream map.
2. Enter repair only if downstream indices are valid and typed adaptive routes exist.
3. Select the first sorted source cell whose resolved terminal differs from its expected destination.
4. Select compatible source parents and compute their net physical volume in the existing order.
5. Reject the attempt if the target is invalid, inactive, or exceeds source runoff.
6. Build the bounded 4× fine corridor and typed route; apply runoff and parent moves only after a valid route reaches the target cell.
7. Re-run the existing drainage resolver. Stop on non-PASS status or after 16 attempts.
8. Reconcile dry-cell destinations and typed transit terminals, then publish the resolved result.

Failure retains the existing partial-mutation contract: a failed candidate route does not apply the source transfer; a successful transfer followed by failed drainage remains visible and the loop stops. This extraction did not introduce rollback or alter retry count. A synthetic test for exact convergence/exhaustion boundaries is not yet present; the integrated seed 285101 regression and pinned digest pass.
