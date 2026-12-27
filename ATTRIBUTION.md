# Attribution and licensing

NimiFusion builds on the reviewed Nimiflow v86 source. NimiFusion-specific development is tracked at https://github.com/deshmukhabhi77/NimiFusion; the exact host baseline and component provenance are recorded in [UPSTREAMS.md](UPSTREAMS.md). The original Nimiflow and CloudStream notices below are retained.

Nimiflow is a modified version of CloudStream (recloudstream/cloudstream). The original CloudStream authors and contributors retain copyright over their contributions. The new branding and Nimiflow-specific modifications are maintained by Abhishek Deshmukh, Dhiyugata Systems (under Swaraj Enterprises).

- Original project: https://github.com/recloudstream/cloudstream
- Corresponding modified source: https://github.com/deshmukhabhi77/Nimiflow/tree/release-1.0.1
- Main license: [GNU General Public License v3.0](LICENSE).
- Retained third-party notices: [Mihon components](shared/src/commonMain/kotlin/com/mihon/LICENSE), [color picker component](shared/src/commonMain/kotlin/com/lagradost/cloudstream4/compose/colorpicker/LICENSE), and any other existing license files and source notices.

Original source headers, license files and history remain intact. Do not remove or misrepresent attribution. For public distribution, use the exact tag/commit and corresponding source archive produced by CI, complete the dependency license review (including native binaries and third-party terms), and include all required source and notices. The tracked-source archive alone does not establish completeness of externally fetched dependency source. See RELEASE_AUDIT.md. No affiliation or endorsement by upstream authors is claimed.

The disabled Nimivue compatibility modules include selected anime source APIs and HTTP/Rx utilities reviewed from Nimivue-Development (Aniyomi, Mihon and Tachiyomi lineage). See docs/nimifusion/RUNTIME.md and runtime-source-map.json. Donor NOTICE and license texts, plus Injekt, RxJava and NanoHTTPD license texts, are retained in app/src/main/assets/licenses/nimivue-source-api/. No donor native player is added.

Nimivue store wire models are adapted from the same reviewed donor under its retained Apache-2.0 notices. Store protocol decoding additionally uses kotlinx.serialization protobuf 1.11.0 (Apache-2.0); see the store guide and packaged store notice/license.
