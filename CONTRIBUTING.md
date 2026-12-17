# Contributing

This repository is public. Comments, docs and commit messages say what the code does. How we host and run it (servers, secrets, internal services) stays out of it.

Secrets never go in a file or a commit message, not even for a moment: every commit of a change is checked for keys, tokens, passwords, private keys and env files, and a change that carries one is not taken.

The code is published here from our own Git server, so a pull request can't be merged on GitHub directly. Open an issue or a pull request anyway: a maintainer brings accepted changes over.

To report a vulnerability, see [SECURITY.md](SECURITY.md).
