# GitHub setup for maintainers

The local repository is initialized on `main`. Publishing and collaborator access require a GitHub owner/repository, visibility choice and collaborator handles. No remote, repository access rule or invitation is created by these documentation files.

## Before the first commit

1. Choose the display name and email to appear in commits. To hide your personal email, optionally enable email privacy in GitHub settings and copy the exact GitHub-provided noreply address. An existing email is also accepted.
2. Configure this repository only, substituting your own values:

```sh
git config --local user.name 'YOUR_PUBLIC_HANDLE'
git config --local user.email 'YOUR_CHOSEN_COMMIT_EMAIL'
git config --local core.hooksPath .githooks
```

3. Run the file scan, inspect/stage the intended sources, then scan the index:

```sh
python3 scripts/check-public-files.py
# Review source files before staging; never force-add private paths.
git add .
python3 scripts/check-public-files.py --staged
git diff --cached --stat
git diff --cached
```

The versioned pre-commit hook checks the staged files without restricting your commit email. For an optional strict noreply check, add `--identity` to the scan command. Hooks are local safeguards, not access control; each clone must opt in and they can be bypassed. Review the public display name too. Commit emails are part of Git metadata even in a private repository; changing configuration later does not rewrite existing commits. See [GitHub commit email guidance](https://docs.github.com/en/account-and-profile/how-tos/email-preferences/setting-your-commit-email-address).

## Publish

Create an empty GitHub repository under the intended owner. Choose public or private deliberately. Do not initialize a second README or unrelated history on GitHub if this repository will be the initial source.

After the staged source and commit identity are reviewed:

```sh
git commit -m 'Initial Steady Gym source'
git remote add origin https://github.com/OWNER/REPOSITORY.git
git push -u origin main
```

Use your normal SSH authentication or a credential manager. Do not put an access token in the remote URL or in files. If GitHub already contains code, fetch and inspect its history before choosing how to combine it; do not force-push over collaborators' work.

Only push Git-managed source. Do not upload the entire workspace, ignored archives or old APKs through the website. Earlier local artifacts may still contain the original private plan.

## Collaborator access and review

In the repository's settings, add the intended GitHub accounts through its collaborator/access controls. Personal repositories distinguish the owner from collaborators; organization repositories offer more granular roles and teams. Use an organization if you need that granularity, and assign only the access needed for the work. Private access invitations must be accepted before collaborators can use it. See [GitHub collaborator guidance](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/repository-access-and-collaboration/inviting-collaborators-to-a-personal-repository).

After the first successful workflow run, configure rules for `main` to require pull requests, review and the `Privacy, build, unit tests and lint` check where supported by your repository/account. Prevent force pushes and deletion of the primary branch. Availability of specific controls depends on GitHub's plan and repository type.

The checked-in workflow uses `pull_request`, read-only permissions, pinned action revisions and no release secrets. It does not publish APKs or invite users. Keep signing and deployment outside untrusted PR checks. These choices follow [GitHub's Actions security guidance](https://docs.github.com/en/actions/reference/security/secure-use).

Before making the repository public, choose an application-code license, review the first CI run, and inspect the published file list and commit author metadata. Dataset licensing is documented separately in `catalog/README.md`.
