# Disclaimer and Terms of Use (TVbox OS)

**Version: v2.0 | Effective date: December 9, 2026 | Applies to: v1.6.0 and later (including v1.6.1)**

> **Please read this document in full before use.** It contains clauses that **exclude or limit the maintainer's liability** and clauses that **impose obligations on, and limit the rights of, users** (shown in bold below). By downloading, installing, running, copying, modifying or otherwise using this project, you confirm that you have read, understood and agreed to all of this document; if you do not agree, stop using the project immediately and delete all copies.
>
> This document is drafted in the style of a professional legal text, but it **does not constitute legal advice for any specific situation, device, content source or jurisdiction**. Where mandatory law in your jurisdiction (in particular consumer protection, copyright, broadcasting and online audiovisual services, and personal information protection rules) conflicts with this document, that mandatory law prevails.

---

## Article 1 — Definitions

1.1 **"This project"** means the source code, build outputs, installation packages (APKs), documentation, examples, official website and other materials of TVbox OS published by the maintainer of this repository.

1.2 **"Maintainer"** means the copyright holder and actual maintainer of this repository (an individual open-source developer, not a commercial entity).

1.3 **"User"** means any natural person, legal person or unincorporated organization that downloads, installs, runs, copies, modifies, redistributes or otherwise uses this project.

1.4 **"Third-party sources"** means the API endpoints (TVBox single-repo / multi-repo JSON), live sources (m3u / m3u8 / txt), programme guides (XMLTV), subtitle URLs entered, imported or pasted by the user, all content they point to, and the operators of those addresses.

1.5 **"Official channels"** means only this repository (https://github.com/looomix/TVboxOS), its Releases page and the official website (https://looomix.github.io/TVboxOS/).

## Article 2 — Nature and Effect of This Document

2.1 **Relationship with the MIT License**: The license terms for copying, modifying and redistributing the code of this project are governed by the MIT License in `LICENSE`. **This document does not narrow, condition or take away the MIT License**; rights that users obtain under the MIT License are not reduced by this document. This document is limited to: (a) warning of risks; (b) allocating liability to the extent permitted by applicable law; and (c) stating the maintainer's position on and handling procedure for third-party sources.

2.2 **Notice of standard-form terms**: This document consists of standard terms prepared in advance by the maintainer for repeated use. The maintainer has highlighted terms that exclude or limit its liability or that otherwise have a material interest for users, as required by Article 496 of the Civil Code of the People's Republic of China. If you object to any term, stop using the project.

2.3 **Liability that cannot be excluded by law**: Under Article 506 of the Civil Code, this document **does not exclude** the maintainer's liability for loss of user property caused by intent or gross negligence, nor any other liability that cannot be excluded under laws or administrative regulations. Any clause excluding or limiting liability does not apply to the extent required by such mandatory provisions.

2.4 **Not legal advice**: This document is not legal advice and cannot replace consultation with a qualified lawyer about your specific situation. Users must assess the legality of their own conduct.

2.5 **Only binds the parties**: This document governs only the relationship between the maintainer and the user; it creates no rights or obligations for third parties and is not a promise, warranty or authorization to any third party.

2.6 **Acceptance and availability**: The full text is published at `DISCLAIMER.md` in the repository root and linked from `README.md`, the official website and Release notes, so users can review it before and during use; the latest version is the text in the repository.

## Article 3 — Nature of the Project and Technical Boundaries

3.1 **General-purpose playback shell**: This project is a general-purpose media playback and interface shell that provides only technical capabilities such as config parsing, list rendering, playback scheduling, subtitle loading, picture-in-picture and local records.

3.2 **No content**: This project does not provide, bundle, host, cache, transcode, index, recommend or republish any films, TV channels, live streams, API endpoints, programme guides or subtitles; it operates no content service; it has no content editors, review board or recommendation team; it runs no personalized recommendation algorithm.

3.3 **No third-party code execution**: As of this version, this project does not include browser-engine sniffing parsers (`parse type=0`) and does not load or execute third-party JS/JAR crawler scripts (`type=3`). Third-party sources are parsed only as **data** (JSON, M3U, XMLTV, subtitle text) and are never run as executable code inside this project. The optional mpv playback engine is a separate third-party component (`libmpv`) under its own license, documented in `NOTICE.md`; it plays media streams only and does not execute code from third-party sources. The above describes the current technical boundaries; the maintainer reserves the right to adjust the technical design in future versions and will update this document accordingly.

3.4 **No accounts, no payment, no revenue sharing**: There is no registration, login or account system; no fees are charged to users; the project takes no share of content or advertising revenue, does not process payments and gains no benefit from any third-party source.

3.5 **Technical neutrality**: The project is neutral toward every content source, operator, region and brand. Compatibility with a config format, protocol or site **does not constitute** a recommendation, authorization, partnership, review or endorsement of that source.

## Article 4 — Eligibility and Lawful Use Obligations

4.1 **Permitted use**: Users **must connect only to content sources they are lawfully entitled to access**, including self-owned or lawfully licensed media servers (e.g. a self-hosted NAS, Emby/Jellyfin), licensed IPTV/OTT services and content released under a public license.

4.2 **Prohibited conduct**: Users must not use this project to:

- (a) make works, performances, sound recordings or video recordings available to the public over an information network without the copyright owner's permission;
- (b) rebroadcast radio and television signals without permission, or provide internet audiovisual programme services without required prior licenses;
- (c) circumvent or disable technological measures adopted by rights holders, or remove or alter rights management information;
- (d) sell, rent, operate on behalf of others, distribute for a fee, publicly screen commercially or otherwise commercially use this project or the content it plays;
- (e) bulk-scrape, mirror, resell or republish any third-party source;
- (f) distribute illegal or harmful information, including obscene or pornographic content, violence or terrorism, or content harming the rights and interests of minors;
- (g) unlawfully intrude into or interfere with another person's network or information system, or access another person's device or data without authorization;
- (h) use this project for telecom or network fraud, gambling, pyramid schemes or other illegal activities.

4.3 **Retaining authorization evidence**: Users must keep their own authorization evidence for the sources they connect to (contracts, license agreements, public license statements, etc.) in case rights holders, regulators or judicial authorities ask. The maintainer has no obligation to provide evidence or explanations on the user's behalf.

4.4 All administrative, civil and criminal liability and losses arising from a user's breach of this Article are borne by the user.

## Article 5 — Third-Party Sources: No Review, No Endorsement, No Monitoring

5.1 The legality, availability, stability, security, content quality and authorization status of third-party sources are the responsibility of the source operators and the user; the maintainer makes no representation, warranty or endorsement.

5.2 **No prior review, continuous monitoring or editorial intervention**: The maintainer neither has nor assumes any obligation to review, screen, edit, rank, recommend or continuously monitor third-party source content, and bears no review, management or joint liability for such content merely because the project can parse or play it.

5.3 **Not a specified network service**: This project does not upload, store or index third-party content; it only sends direct requests to addresses specified by the user based on the user's actions. It therefore is not an information storage space service or search-and-link service under the Regulations on the Protection of the Right to Network Dissemination of Information, nor an automatic access or transmission service under those Regulations.

5.4 **Names and marks**: Third-party names, domains, protocol names or format names appearing in documentation, examples, UI or tests (including but not limited to TVBox, webtv, iptv-org) are used only for technical description and compatibility notes and do not constitute recommendation, authorization, affiliation or quality guarantee.

5.5 **Example sources**: Documentation or UI may include public test sources (e.g. iptv-org's public channel list) only to verify the playback pipeline. Their content and legality are the responsibility of those public projects; users should remove or replace them after testing and verify their accessibility and legality themselves.

5.6 **Inherent risks of third-party sources**: Third-party sources may contain malicious code, phishing pages, hotlinking, privacy collection or may stop at any time. Users should take their own precautions such as network isolation, least privilege and verifying source trustworthiness.

## Article 6 — Network Security, Device and Installation Risks

6.1 **Cleartext transmission risk**: To work with some self-hosted services, this project allows plain HTTP requests (`usesCleartextTraffic`). **Cleartext traffic may be eavesdropped on, tampered with or hijacked.** Users should prefer HTTPS; any consequences of using cleartext sources are borne by the user.

6.2 **LAN service (port 8899)**: When "Configure TV from phone" is enabled, the app starts a local web page on port 8899 and uses a random token plus a 5-minute session limit to reduce accidental misuse on the same subnet. **The token is only a weak safeguard and is not an authentication mechanism.** Users must:

- (a) enable this feature only on a trusted LAN;
- (b) **never map this port to the public internet, expose it through port forwarding, or enable it in public places or untrusted networks**;
- (c) close the page and disable the feature immediately after use.

Any unauthorized access, config tampering, device takeover or information disclosure resulting from failure to follow the above is borne by the user.

6.3 **Installation sources and impersonation risk**: Users must download installers **only from official channels** and verify the source and signing information before installing. **Same-name packages distributed through unofficial channels (third-party app stores, cloud drives, forums, group chats, short-video platforms, etc.) may be repackaged with ads or malicious code; they are unrelated to this project and the maintainer bears no liability for them.** The "TVbox OS" name and icon do not authorize any third-party distribution.

6.4 **Device and system risks**: Running on a rooted device, unofficial firmware, a TV box of unknown origin, or a system without security updates may amplify security risks (including privilege escalation, credential leaks and remote control of the device). Users must assess and bear the consequences themselves.

6.5 **System-level backup**: This project does not perform cloud backup and disables Android automatic backup in the manifest (`allowBackup=false`); app data is written only to the app's private directory on the device. However, some vendor systems or third-party backup tools may force-read app data; such behavior is determined by the OS, vendor tools and user account settings and is **beyond the maintainer's control**.

6.6 **Local logs**: Crash logs are written only to the app's private directory on the device and are not uploaded. If a user shares such logs with others (including in the Issues section), the user should check them for sensitive information such as device identifiers or API addresses.

## Article 7 — Intellectual Property, Names and Trademarks

7.1 The source code of this project is licensed under the MIT License; see `LICENSE`. Any redistribution (including modified distribution) must comply with the MIT License, **retaining the original copyright and permission notices**.

7.2 Third-party trademarks, service marks, interface assets and open-source components involved in the project belong to their respective owners; attribution and license-text obligations for open-source components are fulfilled by this project under their licenses.

7.3 **Clarification of upstream relationship**: This project has **no affiliation, agency, partnership or authorization relationship** with upstream projects such as TVBox or webtv or their maintainers, and has not received their authorization or endorsement; it is an independent implementation. The "TVbox" in the name is a descriptive reference to the config format and compatibility target and does not claim any trademark rights; if a relevant rights holder objects, the maintainer will rename or adjust the wording.

7.4 This repository contains no films, live streams or other copyright-protected content files.

## Article 8 — Infringement Notices and Handling Procedure

8.1 **Notices about third-party sources**: If a rights holder believes a **specific third-party source** infringes its lawful rights, it should assert its rights directly against that source's operator. This project does not control or store such sources and cannot delete or block their content on their behalf.

8.2 **Notices about this repository**: If a rights holder believes the **code, documentation, images or APKs** in this repository themselves infringe, it may submit a written notice. To help verification, the notice should include (with reference to Article 14 of the Regulations on the Protection of the Right to Network Dissemination of Information):

- (a) the rights holder's name and valid contact details (including email);
- (b) proof of ownership (copyright registration certificate, chain of authorization, proof of first publication, etc.);
- (c) the specific location of the allegedly infringing material (file path, commit record, page URL, Release tag);
- (d) preliminary proof of infringement and necessary explanation;
- (e) a statement that the notice is truthful and a commitment to bear liability for an erroneous notice.

8.3 **Submission channel**: Submit via repository Issues (https://github.com/looomix/TVboxOS/issues) with a title starting with "[IP Notice]"; you may also use other maintainer contact details published in the repository. To preserve evidence, we recommend also providing verifiable written documents.

8.4 **Handling time and measures**: After receiving a compliant notice, the maintainer will complete a preliminary verification within a reasonable time (usually no more than 7 business days) and may delete, replace, remove links or withdraw the relevant Release, and will inform the notifying party of the outcome. For notices that clearly do not meet the requirements, the maintainer may request correction first.

8.5 **Counter-notice**: An allegedly infringing contributor or user may submit a written statement (with reference to Article 16 of the Regulations on the Protection of the Right to Network Dissemination of Information) stating reasons and evidence that no infringement exists; after verification the maintainer may restore the material (with reference to Article 17 of those Regulations).

8.6 **Erroneous notices and abuse**: Under Article 1195 of the Civil Code, a notifying party is liable for damage caused to others by an erroneous notice. For malicious complaints, false statements or coercive claims, the maintainer reserves the right to pursue liability and publicly explain the situation.

8.7 **Nature of this Article**: This Article is a handling mechanism voluntarily established by the maintainer and **does not constitute** an acknowledgment of any obligation to conduct prior review or continuous monitoring of third-party content.

## Article 9 — Privacy and Personal Information

9.1 This project collects and uploads no personal information, contains no analytics or advertising SDKs, and does not request contacts, location, SMS, storage read/write or phone-state permissions; it requests only permissions necessary to operate (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `WAKE_LOCK`).

9.2 Settings, favorites, watch history, intro/outro marks, pinned/hidden sites and crash logs are written only to the app's private directory on the device; uninstalling the app deletes this data (for system-level backup see Article 6.5).

9.3 Network requests initiated by the user disclose necessary technical information such as IP address, User-Agent and request time to third-party addresses entered by the user. Such disclosure is decided by and is the responsibility of the user; how third parties handle that information is governed by their own privacy policies.

9.4 Users should not enter other people's personal information, trade secrets or other sensitive information into API addresses, subtitle URLs or the LAN config page.

9.5 **Minors**: Minors should read this document with a guardian and use the project with the guardian's consent. Guardians should fulfil their duties under the Law on the Protection of Minors and reasonably control usage time and content sources.

9.6 **Commitment to changes**: If a future version introduces any collection, analytics, account or cloud-sync feature, the maintainer will prominently note it in the release notes and revise this document accordingly; until such revision takes effect, current data handling practices will not change.

## Article 10 — No Warranty

10.1 This project is provided "AS IS" and "AS AVAILABLE". To the maximum extent permitted by applicable law, the maintainer makes no express or implied warranties, including but not limited to merchantability, fitness for a particular purpose, non-infringement, freedom from viruses, error-free operation, uninterrupted operation, compatibility, accuracy or timeliness.

10.2 The maintainer does not guarantee that this project works on every device, OS version, network environment or third-party source, nor that any defect will be fixed.

10.3 Users should back up their data before installing and assess the risks of running the project on a particular device (especially rooted devices, unofficial systems or TV boxes of unknown origin).

10.4 This project is free open-source software; there is no consideration, service-level commitment or availability commitment of any kind, and the maintainer has no obligation to provide technical support, bug fixes or version updates.

## Article 11 — Limitation of Liability

11.1 To the maximum extent permitted by applicable law, the maintainer is not liable for any indirect, incidental, special, punitive, exemplary or consequential loss, including but not limited to loss of profits, loss of data, device damage, business interruption, third-party claims, administrative penalties or criminal liability.

11.2 The limitation in the preceding paragraph applies whether or not the user has been advised of the possibility of such loss.

11.3 To the maximum extent permitted by applicable law, the maintainer's aggregate liability for this project is limited to the consideration actually paid by the user for using the project; because the project is provided free of charge, that limit is zero. **This paragraph is a risk-allocation statement and applies only to the extent permitted by law; liability that cannot be excluded under Article 2.3 is not affected by this paragraph.**

11.4 If applicable law does not allow the exclusion or limitation of a type of liability, this Article applies to the minimum extent permitted by that law and the remaining provisions remain in effect.

## Article 12 — User Indemnity

If a user's breach of this document, breach of applicable law or infringement of third-party rights causes the maintainer to suffer any claim, lawsuit, penalty, loss or reasonable expense (including legal fees, appraisal fees, notarization fees and travel expenses), the user shall fully indemnify the maintainer and hold it harmless. **This paragraph applies to the extent permitted by applicable law; it does not limit liability that cannot be excluded in advance by law or rights that consumers enjoy by law.**

## Article 13 — Compliance, Territorial Restrictions and Export Controls

13.1 Users must ensure their use complies with the laws, administrative regulations and regulatory requirements of their location and the source location, including but not limited to copyright, broadcasting and internet audiovisual programmes, cybersecurity, data security, personal information protection, protection of minors, advertising and anti-unfair competition.

13.2 If the law of the user's location prohibits use of this project or some of its features, the user must stop using it immediately; the maintainer bears no liability for such prohibition.

13.3 Users must not use this project for export-controlled, economically sanctioned or otherwise restricted purposes, nor provide this project or derivative versions to sanctioned parties.

13.4 Users must determine for themselves the licensing requirements and restrictions applicable to the project's features (especially live TV, third-party source parsing and LAN remote control) in their jurisdiction.

## Article 14 — Changes, Termination, Severability and Entire Agreement

14.1 The maintainer may update this project, this document or the feature scope at any time without prior notice; an updated document takes effect when published in the repository. For material changes adverse to users, the maintainer will give notice via a repository announcement or release notes.

14.2 **Boundaries of "termination of license"**: An MIT license grant is irrevocable once made. If a user breaches this document, the maintainer **has no right to revoke** rights already granted under the MIT License, but may, to the extent permitted by law, stop providing updates, technical support and official distribution channels, and assert corresponding liability for the breach.

14.3 If any provision of this document is held invalid or unenforceable, the remaining provisions remain in effect; the provision shall be adjusted to the minimum extent necessary to reflect its original intent.

14.4 This document and `LICENSE` together constitute the entire agreement between the user and the maintainer regarding this project and supersede prior oral or written statements. **Code licensing matters** are governed by `LICENSE`; **risk warnings and liability allocation** are governed by this document.

14.5 If the maintainer transfers the project or stops maintaining it, the rights and obligations under this document pass to the transferee or successor; the maintainer will announce this in the repository.

## Article 15 — Governing Law and Dispute Resolution

15.1 This document is governed by the laws of the People's Republic of China (excluding conflict-of-law rules).

15.2 Disputes arising from this project should first be resolved through friendly negotiation; if negotiation fails, they shall be submitted to a competent people's court at the maintainer's domicile.

15.3 To the extent permitted by applicable law, users agree to assert claims individually and not through class actions; this paragraph does not apply in jurisdictions where class-action mechanisms are mandatory.

15.4 **Users outside China**: This document does not affect rights granted by mandatory law in the user's jurisdiction (especially consumer protection and personal information protection law); where it conflicts with such mandatory law, that law prevails.

15.5 This document is executed in English. Any translation or summary in another language is for convenience only and does not vary the English version.

## Article 16 — Contact

- Infringement notices (title marked `[IP Notice]`), licensing questions, security vulnerabilities: https://github.com/looomix/TVboxOS/issues
- When reporting a security vulnerability, do not disclose directly exploitable details in a public Issue; describe the situation first and ask to move to a private channel.

---

## Appendix A: Plain-language summary (non-binding)

This project is a generic media player shell for Android (TV and mobile). It ships **no content**: no films, channels, live streams, sources, scrapes, or indexes. All content is supplied by the user through third-party configuration endpoints the user enters themselves. The maintainer does not review, host, monitor, or endorse those sources, and does not execute third-party JavaScript/JAR crawlers.

Use the software only with sources you are legally entitled to access. Do not use it to redistribute copyrighted works, relay broadcast signals without a licence, circumvent technological protection measures, or operate a commercial streaming service. Only install builds obtained from this repository's Releases or the official site; repackaged APKs from other channels are not ours.

The software is provided "AS IS", without warranty of any kind, and is distributed under the MIT License, which governs your rights in the code and prevails over this notice in case of conflict. This notice allocates risk only to the extent permitted by applicable law; it does not exclude liability that cannot lawfully be excluded, and it does not diminish mandatory consumer or data-protection rights you may have in your jurisdiction. The English text controls.

---

## Revision history

| Version | Date | Key changes |
| --- | --- | --- |
| v1.0 | 2025 | Initial disclaimer (embedded in `README.md`) |
| v2.0 | 2026-12-09 | Standalone document; clarified hierarchy with the MIT License; added standard-form terms notice and reservation of non-excludable liability; added technical boundaries (no third-party code execution), cleartext transmission, port-8899 LAN service, impersonated installers, system-level backup and other risk clauses; detailed infringement notices into requirements, time limits, counter-notice and liability for erroneous notices; resolved "termination of license" conflict with irrevocable MIT grant; added priority of foreign mandatory law and an English summary |