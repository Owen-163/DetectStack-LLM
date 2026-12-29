# Cucumber Disease Inspection (Reference Example)

This folder contains 10 curated sample leaf images (2 per class) demonstrating how the `cucumber_disease` domain profile runs on DetectStack-LLM:

- `samples/black_rot_{1,2}.jpg` (`Black_rot` / 黑腐病)
- `samples/downy_mildew_{1,2}.jpg` (`Downey_mildew` / 霜霉病)
- `samples/esca_{1,2}.jpg` (`Esca` / 褐斑病)
- `samples/leaf_blight_{1,2}.jpg` (`Leaf_blight` / 叶枯病)
- `samples/healthy_{1,2}.jpg` (`Healthy` / 健康)

> No proprietary model weights or fine-tuned LLM datasets are bundled. Use `DETECTOR_BACKEND=mock` and `LLM_PROVIDER=mock` to verify the full pipeline immediately, or attach your own `.onnx`/`.pt` weights and OpenAI-compatible / vLLM / Ollama LLM endpoint.


## Sample provenance

The project contributors confirm the ten included leaf sample photos are team-produced reference materials. They illustrate the cucumber profile and are not a benchmark dataset or evidence of measured model accuracy.
