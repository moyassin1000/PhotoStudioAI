"""Optional single-owner self-hosted inference gateway. No models or secrets bundled."""
import os, io, base64, secrets, threading
from collections import Counter
from functools import lru_cache
from PIL import Image, ImageDraw
from fastapi import FastAPI, Request, HTTPException
from fastapi.responses import JSONResponse

app = FastAPI(docs_url=None, redoc_url=None)
lock = threading.Lock()
counts = Counter()
MAX_BODY = 26 * 1024 * 1024
Image.MAX_IMAGE_PIXELS = 4096 * 4096
TASKS = {"upscale", "remove", "restore", "colorize", "edit", "generate", "arabic_ocr"}

def authorize(request):
    expected = os.environ.get("PSAI_TOKEN", "")
    if len(expected) < 24 or not secrets.compare_digest(request.headers.get("authorization", ""), "Bearer " + expected):
        raise HTTPException(401, "Unauthorized")

def model_dir(name):
    path = os.environ.get(name, "")
    if not os.path.isdir(path):
        raise HTTPException(503, "Model not configured")
    return path

def device():
    import torch
    return "cuda" if torch.cuda.is_available() else "cpu"

@lru_cache(maxsize=1)
def pipeline(task):
    import torch
    from diffusers import AutoPipelineForText2Image, AutoPipelineForInpainting, StableDiffusionInstructPix2PixPipeline
    cls, env = {
        "generate": (AutoPipelineForText2Image, "PSAI_GENERATE_MODEL"),
        "remove": (AutoPipelineForInpainting, "PSAI_INPAINT_MODEL"),
        "edit": (StableDiffusionInstructPix2PixPipeline, "PSAI_EDIT_MODEL"),
    }[task]
    dev = device()
    return cls.from_pretrained(model_dir(env), local_files_only=True, torch_dtype=torch.float16 if dev == "cuda" else torch.float32).to(dev)

@lru_cache(maxsize=1)
def superres():
    from transformers import Swin2SRForImageSuperResolution, Swin2SRImageProcessor
    path = model_dir("PSAI_UPSCALE_MODEL")
    return Swin2SRImageProcessor.from_pretrained(path, local_files_only=True), Swin2SRForImageSuperResolution.from_pretrained(path, local_files_only=True).to(device()).eval()

def decode(value):
    if not isinstance(value, str): raise HTTPException(400, "Image required")
    try:
        with Image.open(io.BytesIO(base64.b64decode(value, validate=True))) as im:
            if im.width > 4096 or im.height > 4096: raise ValueError()
            return im.convert("RGB")
    except Exception:
        raise HTTPException(400, "Invalid image")

def bounded(im, edge=768):
    im = im.copy()
    im.thumbnail((edge, edge))
    return im

def process(data):
    task = data.get("task")
    if task not in TASKS: raise HTTPException(400, "Unknown task")
    if os.environ.get("PSAI_ENABLE_AI") != "1": raise HTTPException(503, "AI disabled")
    prompt = str(data.get("prompt", ""))[:500]
    im = None if task == "generate" else decode(data.get("image"))
    if task == "arabic_ocr":
        import pytesseract
        return {"text": pytesseract.image_to_string(im, lang="ara+eng", timeout=45)[:50000]}
    if task == "upscale":
        import torch
        import numpy as np
        processor, model = superres()
        im = bounded(im, 768)
        inputs = processor(images=im, return_tensors="pt")
        with torch.inference_mode():
            out = model(pixel_values=inputs.pixel_values.to(device())).reconstruction[0]
        arr = (out.detach().float().cpu().clamp(0, 1).permute(1,2,0).numpy()*255).round().astype(np.uint8)
        result = Image.fromarray(arr)
    elif task == "generate":
        if not prompt.strip(): raise HTTPException(400, "Prompt required")
        result = pipeline("generate")(prompt=prompt, height=512, width=512, num_inference_steps=25).images[0]
    elif task == "remove":
        original = bounded(im, 768)
        w,h = original.size
        x,y = float(data.get("x", .5)), float(data.get("y", .5))
        r = float(data.get("radius", .04))
        if not (0<=x<=1 and 0<=y<=1 and .015<=r<=.18): raise HTTPException(400,"Invalid selection")
        mask = Image.new("L", (w,h))
        radius=min(w,h)*r
        ImageDraw.Draw(mask).ellipse((x*w-radius,y*h-radius,x*w+radius,y*h+radius),fill=255)
        # Inpainting model uses a square input; composite only the selected area back.
        edit = pipeline("remove")(prompt=prompt or "natural continuation of the surrounding background, no object",image=original.resize((512,512)),mask_image=mask.resize((512,512)),height=512,width=512,num_inference_steps=25).images[0]
        result = Image.composite(edit.resize((w,h)),original,mask)
    else:
        instructions = {"restore":"Restore this old photograph, repair scratches and damage, preserve composition and identity as closely as possible.","colorize":"Colorize this black and white photograph with natural realistic colors, preserve composition."}
        instruction = instructions.get(task, prompt)
        if not instruction.strip(): raise HTTPException(400,"Prompt required")
        result = pipeline("edit")(prompt=instruction,image=bounded(im,512),num_inference_steps=25,image_guidance_scale=1.5).images[0]
    result.thumbnail((4096,4096))
    buf=io.BytesIO();result.save(buf,format="PNG")
    return {"image":base64.b64encode(buf.getvalue()).decode("ascii")}

@app.post("/v1/process")
async def infer(request: Request):
    authorize(request)
    body=bytearray()
    async for chunk in request.stream():
        body.extend(chunk)
        if len(body)>MAX_BODY: raise HTTPException(413,"Request too large")
    import json
    try: data=json.loads(body)
    except Exception: raise HTTPException(400,"Invalid JSON")
    if not isinstance(data,dict): raise HTTPException(400,"Invalid request")
    if not lock.acquire(blocking=False): raise HTTPException(429,"Server busy")
    try:
        from starlette.concurrency import run_in_threadpool
        result=await run_in_threadpool(process,data)
        counts["success"]+=1
        return JSONResponse(result, headers={"Cache-Control":"no-store"})
    except HTTPException:
        counts["failed"]+=1
        raise
    except Exception:
        counts["failed"]+=1
        raise HTTPException(503,"Model processing failed")
    finally: lock.release()

@app.get("/v1/admin/status")
def status(request: Request):
    # Separate admin secret; never use an app token for administration.
    expected=os.environ.get("PSAI_ADMIN_TOKEN","")
    if len(expected)<24 or not secrets.compare_digest(request.headers.get("authorization",""),"Bearer "+expected):
        raise HTTPException(401,"Unauthorized")
    return {"enabled":os.environ.get("PSAI_ENABLE_AI")=="1","session_counts":dict(counts)}
