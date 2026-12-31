# AI models: research and proposal

> **Decided 31 December 2026:** Gemma 4 E2B (2.48 GB) is not used, because the phone does not have the space.
> Its results stay below for comparison. The other three models come to about 427 MB.
>
> Small summary models still in the running, all from litert-community on Hugging Face:
>
> | Model | Bytes | Licence | Tried here |
> | --- | --- | --- | --- |
> | None: title and key lines picked by rules | 0 | | Not yet |
> | Google 200M summariser | 117,587,968 | Gemma | No. Made for a banned library, and it is not known whether LiteRT-LM can run it |
> | LFM2.5 350M, 4-bit | 248,053,760 | Its own ("other") | No |
> | Qwen3 0.6B, 4-bit | 347,251,840 | Apache 2.0 | No |
> | Granite 4.0 H 350M, 8-bit | 436,060,160 | Apache 2.0 | No |
> | Qwen3.5 0.8B, 4/8-bit | 486,539,264 | Apache 2.0 | Yes: about 5 of 7 usable, one invented fact |
>
> They get the same test on made-up documents before one is proposed for stage 3.

Checked on 31 December 2026 against the publishers' own pages, files and hashes. Proposal only:
nothing here has run on a Snapdragon 8 Gen 2 yet.

## Proposed

| Job | Model | Size (bytes) | Licence |
| --- | --- | --- | --- |
| Similar documents, folder choice, search by meaning | EmbeddingGemma 2 Text 270M | 164,626,432 | Apache 2.0 |
| Similar images | SigLIP 2 base (same file as PhotoSort) | 185,437,744 | Apache 2.0 |
| Reading scans and screenshots | PP-OCRv6 Small: find text | 12,380,664 | Apache 2.0 |
| | PP-OCRv6 Small: read lines (320, 640 and 960 wide) | 21,477,068 + 21,477,068 + 21,476,976 | Apache 2.0 |

All come from `huggingface.co/litert-community`, pinned to one commit:

| File | Repository and commit | SHA-256 |
| --- | --- | --- |
| `gemma-4-E2B-it.litertlm` | gemma-4-E2B-it-litert-lm `c6a1202a829ddd234650c1adaebfa7215c935c8b` | `3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415` |
| `embeddinggemma-2-text-270m.litertlm` | embeddinggemma-2-text-270m-litert-lm `9be6e8b90982095dc05c2bd162e4b954ee4dbac7` | `2d079ee2f6f066b1f368e8d7c819f55214eaef1d0513b312321901f30ab286fb` |
| `siglip2_base_224_fp16.tflite` | SigLIP2-base-patch16-224 `93716993cac555d3dbbf5e72887083d37427fa1e` | `a30ebb7b3ee15eaa68a18f9ab6a2ed740c15c343d25d898dc482317473320854` |
| `ppocrv6_small_det_640_fp32.tflite` | PP-OCRv6-Small-LiteRT `aad5c6d75018aeba40523c2fcc20c3a4673f3c5c` | `ec9430b6e592ffb28e83b6bab539262a30d267d2475c136b193926ad83835768` |
| `ppocrv6_small_rec_320_fp32.tflite` | as above | `569bae77214a57476106ae66996f4ba4ef3ac66f81d150966c44e31a8fb0ae36` |
| `ppocrv6_small_rec_640_fp32.tflite` | as above | `904c9a589763123d8a4c01d205c78669cfe3723b2a23b2221bdeb26fccc66a5d` |
| `ppocrv6_small_rec_960_fp32.tflite` | as above | `cc72f0f41729e0e5d66194ff657d25cdd10646a2066a780e01b13357135e553e` |
| `characters.json` | as above | `9c89db8aa95ad30c83ee305d53d366c6bba3f85ff2eab0375ef345fd50b0674a` |

The Gemma and EmbeddingGemma files were downloaded and their hashes matched. The `characters.json`
hash was worked out from a download. The SigLIP 2 row is from PhotoSort. The other hashes are the ones Hugging Face lists.

## Speed and memory

No publisher gives figures for the Snapdragon 8 Gen 2. Published figures are for newer chips:

| Model | Phone | Processor | Graphics chip | Memory |
| --- | --- | --- | --- | --- |
| Gemma 4 E2B | S26 Ultra | 557 tokens/s read, 47 written | 3,808 read, 52 written | 1,733 MB / 676 MB (main memory only) |
| EmbeddingGemma 2 Text | S26 Ultra | 27 ms | 26 ms | 334 MB / 333 MB |
| PP-OCRv6 find text | S26 | 62 ms | 14 ms (FP32) | not published |
| PP-OCRv6 read a line | S26 | 5 to 16 ms | 3 to 7 ms (FP32) | not published |
| SigLIP 2 | S23 Ultra (our own PhotoSort timing) | about 300 ms | 54 ms | not measured |

For the S23 Ultra, the maker of the Loci app reports a median of 14 tokens a second for Gemma 4 E2B
and 3.6 s to the first word, on 52 phones (askloci.ai/speed). It counts four letters as one token, and
does not say which chip was used. **Estimate** from that: 6 to 8 seconds a file, so about 2 hours for 1,000 files.

## Tried here, on 7 invented documents (a computer's processor, LiteRT-LM 0.21.0)

A small smoke test. It shows behaviour, not phone speed, and is too small for accuracy figures.

| | Right folder | Summaries |
| --- | --- | --- |
| EmbeddingGemma 2 Text | 7 of 7 (one was close to a tie) | not its job |
| Gemma 4 E2B | asked with the summary: often ignored the format | 7 of 7 fair, some dull |
| Qwen3.5 0.8B, 4/8-bit (486,539,264 bytes, Apache 2.0) | asked with the summary: gave no usable folder | invented a fact in one ("released in 2024") and garbled another |

One document contained orders to the AI. With the first prompt, Qwen wrote that the file "is being
deleted". Gemma ignored the orders. With the second prompt both ignored them.

What follows from this:

- Folders are chosen by similarity and rules, never by the summary model.
- The summary model writes one sentence and nothing else. It gets no tools, and no code reads its
  answer as a command.
- A summary is labelled as written by AI. Amounts, dates and names that are not in the file's text are not shown.

## Libraries

| Library | Internet permission in its manifest | Network functions in its arm64 code |
| --- | --- | --- |
| `litertlm-android` 0.21.0 | none | none found |
| `litert-ynnpack` 2.5.0 (its new processor part) | none | none found |
| `litert` 2.5.0 | none | not checked |
| `litert-gpu` 2.5.0 | none | none found |

It also brings in Gson, kotlin-reflect and coroutines. The build check on the final merged manifest still decides.

Known open problems in LiteRT-LM that shape the design:

- Issue 5289: a summary can hang for ever on the processor in 0.21.0. So the AI runs in its own process with a time limit, and is restarted if stuck.
- Issues 4315 and 3992: starting a model on the graphics chip can freeze the screen for about 0.6 s. The Kotlin library cannot yet lower its priority.
- Issue 4766: on a Galaxy S23 the AI chip (NPU) miscopied digits in long prompts. It also needs Qualcomm's own library. Not used.
- Issue 4001: a larger Gemma model scrambled digits past about 2,048 tokens in 16 bits on an Adreno chip. Prompts will be kept well below that, and checked.
- PP-OCRv6's own card: 27 of 37 checks passed in the graphics chip's default mode, 37 of 37 in FP32. Use FP32 only.

Android 17 also limits an app's memory by the phone's total. Whether Gemma stays under it must be measured. The
exit reason to look for is `MemoryLimiter:AnonSwap`.

## Looked at and not proposed

- Gemma 3 1B: needs a Hugging Face login to download, and the older Gemma licence.
- Google's 200M summariser (117,587,968 bytes): made for MediaPipe Tasks, which this app bans, and the older Gemma licence.
- LFM 2.5 and Falcon H1: not under a standard open licence.
- EmbeddingGemma 2 Text-Vision (387,710,976 bytes): could replace both similarity models and find pictures by words. Worth a test in stage 3.
- PP-OCRv5: older, and its 16-bit files did not run on LiteRT's fast processor code.

## Without a model

- PDF: Android's `PdfRenderer` gives page pictures and, from Android 15, `getTextContents()`. Android's own guide says to run it in a separate isolated process for untrusted files.
- docx, xlsx, pptx, odt, epub: Android's zip and XML readers, with limits.
