# Delivery document, Jira clean-up and versioned Kubernetes manifest

**Approved on:** PENDING — proposed in the PR of branch `task/HH-98-delivery-jira-notes`
**Approved by:** PENDING team review
**Used for:** auditing the project against `REQUIREMENT.md`, tidying the Jira board, and writing `DELIVERY.md` with
the improvements, the Kubernetes deployment on the Raspberry Pi and the real sprint history (HH-97, HH-98)

## Prompt

The prompts were written in Catalan and are kept verbatim below (NFR-07 asks to preserve the exact prompt). They were
sent one after another in the same session.

```text
1. Vull que em facis una auditoria del contingut d'aquest projecte. Tens les directrius obligatories, i les
   implementacions optatives a REQUIREMENT.md. El que vull que facis es revisar els requeriments obligatoris que ens
   va indicar el professor amb els criteris d'acceptació i em diguis les mancances en la nostra implementació. Dels
   que no ho puguis identificar perque son implementacions externes, marca-les al document per revisar apart. Fes-me
   un informe md al escriptori. Disposes d'accés al Jira també on hi és tot el que hem fet, incloses les
   implementacions optatives per pujar nota.
   M'has d'indicar els punts que puguin tenir mancances o faltin coses. volem treure la màxima nota.
2. arregla això del Jira perque tingui sentit. <the Jira section of the audit report>
3. hi ha un sprint 1 tancat per error que es podia eliminar
4. No passa res, pots redactar-ho al delivery.md
5. inclou captures de pantalla
6. lo de la raspberry i cubernetes també ho pots documentar allí. Ara et tens accés ssh, pots posar també al md les
   captures pertinents i configutacions.
7. pots posar-ho també les ampliacions en una llista i el grau d'assoliment i detall.
8. fes tot, però no pengis el commit. Ho faré jo
9. en base a tot el context que tens, crea el confluence.
10. no et fiis massa de les decisions de les actes. revisa el codi
11. edita les actes perque coincideixin mb les accions del repo, i actualitza confluence i jira.
```

Summary in English: audit the project against the acceptance criteria of `REQUIREMENT.md` and Jira; fix the Jira
board (sprint goals, epics, assignees, retro action points, post mortem, delete the sprint closed by mistake);
document in `DELIVERY.md` what Jira cannot fix (dates of closed sprints), the improvements with their degree of
achievement, and the Raspberry Pi / K3s deployment with its configuration and screenshots; commit without pushing;
create the Confluence space from that context, checking every statement of the minutes against the code and git.

## Notes

* Jira does not allow editing the dates of a closed sprint, so the real dates (from the ceremony minutes) are in
  `DELIVERY.md`, section 4.
* `k8s/protube.yaml` is the manifest applied on the Pi (`~/protube-k8s.yaml`), copied over SSH; it only references
  the Secrets. `k8s/configmap.example.yaml` has the keys of the ConfigMap running on the cluster (Google client id
  left empty) and `k8s/secrets.example.yaml` only placeholders.
* Story points were only added where the minutes record them (HH-70, HH-95): estimating the rest afterwards would
  change the committed and delivered points of the minutes.
* The screenshots of `docs/images/k8s/` were taken through the Cloudflare Quick Tunnel of the Pi; its URL changes
  when the `cloudflared` pod restarts.
* The minutes are not trusted as a source of facts: what each sprint delivered comes from the merged PRs, and
  statements of the minutes that the code contradicts are listed in the post mortem (HH-98).
* The minutes (.docx attached in Jira) were corrected paragraph by paragraph against the git history and the code,
  keeping attendance, votes and opinions, with a revision note at the end of each one; the originals are kept
  outside Jira.
