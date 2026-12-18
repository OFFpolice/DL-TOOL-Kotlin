import os
import sys
import json
import re
import yt_dlp

def format_bytes_str(num_bytes):
    if not num_bytes or num_bytes <= 0:
        return ""
    if num_bytes < 1024 * 1024:
        return f"~{num_bytes / 1024:.0f} КБ"
    elif num_bytes < 1024 * 1024 * 1024:
        return f"~{num_bytes / (1024 * 1024):.1f} МБ"
    else:
        return f"~{num_bytes / (1024 * 1024 * 1024):.2f} ГБ"

def get_video_info(url):
    try:
        ydl_opts = {
            'quiet': True,
            'no_warnings': True,
            'nocheckcertificate': True,
        }
        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            info = ydl.extract_info(url, download=False)
            
            title = info.get('title', 'Видео')
            thumbnail = info.get('thumbnail', '')
            uploader = info.get('uploader', info.get('channel', ''))
            duration_sec = info.get('duration', 0)
            
            duration_str = ""
            if duration_sec:
                m, s = divmod(int(duration_sec), 60)
                h, m = divmod(m, 60)
                if h > 0:
                    duration_str = f"{h}:{m:02d}:{s:02d}"
                else:
                    duration_str = f"{m:02d}:{s:02d}"

            raw_formats = info.get('formats', [])
            formats_list = []
            
            # Determine best audio stream size for adding to video-only DASH formats
            best_audio_bytes = 0
            for fmt in raw_formats:
                vcodec = fmt.get('vcodec', '')
                acodec = fmt.get('acodec', '')
                if (vcodec == 'none' or not vcodec) and acodec != 'none':
                    fs = fmt.get('filesize') or fmt.get('filesize_approx') or 0
                    if not fs and duration_sec and fmt.get('abr'):
                        fs = (fmt.get('abr') * 1000 / 8) * duration_sec
                    if fs > best_audio_bytes:
                        best_audio_bytes = fs
            
            if not best_audio_bytes and duration_sec:
                best_audio_bytes = (128 * 1000 / 8) * duration_sec

            seen_heights = set()
            max_calculated_bytes = info.get('filesize') or info.get('filesize_approx') or 0
            
            for fmt in raw_formats:
                height = fmt.get('height')
                ext = fmt.get('ext', 'mp4')
                filesize = fmt.get('filesize') or fmt.get('filesize_approx') or 0
                
                if not filesize and duration_sec:
                    tbr = fmt.get('tbr') or fmt.get('vbr') or 0
                    if tbr:
                        filesize = (tbr * 1000 / 8) * duration_sec
                
                is_video_only = (fmt.get('acodec') == 'none')
                total_bytes = filesize + (best_audio_bytes if is_video_only and filesize > 0 else 0)

                if total_bytes > max_calculated_bytes:
                    max_calculated_bytes = total_bytes

                size_str = format_bytes_str(total_bytes)
                if not size_str:
                    size_str = "~МБ"
                
                if height and height not in seen_heights and height in [2160, 1440, 1080, 720, 480, 360, 240, 144]:
                    seen_heights.add(height)
                    label_text = f"{height}p"
                    if height == 2160:
                        label_text = "4K Ultra HD"
                    elif height == 1440:
                        label_text = "1440p QHD"
                    elif height == 1080:
                        label_text = "1080p Full HD"
                    elif height == 720:
                        label_text = "720p HD"
                    elif height == 480:
                        label_text = "480p SD"
                    elif height == 240:
                        label_text = "240p SD"
                    
                    formats_list.append({
                        "format_id": f"best[height<={height}][ext=mp4]/best[height<={height}]",
                        "label": label_text,
                        "ext": ext,
                        "size": size_str,
                        "height": height,
                        "is_audio": False
                    })
            
            # Sort heights descending
            formats_list.sort(key=lambda x: x.get('height', 0), reverse=True)
            
            # Insert best combined MP4 at top
            top_size_str = format_bytes_str(max_calculated_bytes) if max_calculated_bytes > 0 else "best"
            formats_list.insert(0, {
                "format_id": "best[ext=mp4]/best",
                "label": "Авто",
                "ext": "mp4",
                "size": top_size_str,
                "height": 9999,
                "is_audio": False
            })
            
            # Add audio option at bottom
            audio_size_str = format_bytes_str(best_audio_bytes) if best_audio_bytes > 0 else "Аудио"
            formats_list.append({
                "format_id": "bestaudio[ext=m4a]/bestaudio/best",
                "label": "Аудио",
                "ext": "m4a",
                "size": audio_size_str,
                "height": 0,
                "is_audio": True
            })

            # Add thumbnail option at bottom
            if thumbnail:
                formats_list.append({
                    "format_id": "thumbnail",
                    "label": "Обложка",
                    "ext": "jpg",
                    "size": "Картинка",
                    "height": -1,
                    "is_audio": False
                })

            return {
                "success": True,
                "title": title,
                "thumbnail": thumbnail,
                "uploader": uploader,
                "duration": duration_str,
                "formats": formats_list,
                "error": ""
            }
    except Exception as e:
        return {
            "success": False,
            "title": "",
            "thumbnail": "",
            "uploader": "",
            "duration": "",
            "formats": [],
            "error": str(e)
        }

def download_video(url, download_path, filename, format_id="best[ext=mp4]/best", progress_listener=None):
    try:
        # Create output path if it doesn't exist
        if not os.path.exists(download_path):
            try:
                os.makedirs(download_path, exist_ok=True)
            except Exception:
                pass
                
        # Define output template for yt-dlp
        outtmpl = os.path.join(download_path, filename)
        
        def my_hook(d):
            if progress_listener is not None:
                try:
                    if progress_listener.isCancelled():
                        raise Exception("DOWNLOAD_CANCELLED")
                except Exception as e:
                    if "DOWNLOAD_CANCELLED" in str(e):
                        raise e

            if d.get('status') == 'downloading' and progress_listener is not None:
                total = d.get('total_bytes') or d.get('total_bytes_estimate') or 0
                downloaded = d.get('downloaded_bytes', 0)
                percent = float((downloaded / total) * 100.0) if total > 0 else 0.0
                speed = d.get('speed') or 0
                try:
                    progress_listener.onProgress(
                        int(downloaded),
                        int(total),
                        float(percent),
                        int(speed)
                    )
                except Exception:
                    pass

        ydl_opts = {
            'format': format_id,
            'outtmpl': outtmpl,
            'quiet': True,
            'no_warnings': True,
            'nocheckcertificate': True,
            'progress_hooks': [my_hook],
        }
        
        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            # Download and extract info
            info = ydl.extract_info(url, download=True)
            title = info.get('title', 'Видео') if info else 'Видео'

            actual_path = outtmpl
            if info:
                req_downloads = info.get('requested_downloads') or []
                for dl in req_downloads:
                    fp = dl.get('filepath')
                    if fp and os.path.exists(fp):
                        actual_path = fp
                        break
                if not os.path.exists(actual_path):
                    try:
                        prepared = ydl.prepare_filename(info)
                        if prepared and os.path.exists(prepared):
                            actual_path = prepared
                    except Exception:
                        pass

            if not os.path.exists(actual_path) and os.path.isdir(download_path):
                base_prefix = os.path.splitext(filename)[0]
                for entry in os.listdir(download_path):
                    if entry.startswith(base_prefix) and not entry.endswith(('.part', '.ytdl')):
                        candidate = os.path.join(download_path, entry)
                        if os.path.isfile(candidate):
                            actual_path = candidate
                            break

            actual_size = os.path.getsize(actual_path) if os.path.exists(actual_path) else 0
            return {
                "success": True,
                "title": title,
                "filepath": actual_path,
                "filesize": int(actual_size),
                "error": ""
            }
    except Exception as e:
        err_str = str(e)
        if "DOWNLOAD_CANCELLED" in err_str:
            return {
                "success": False,
                "title": "",
                "error": "DOWNLOAD_CANCELLED"
            }
        return {
            "success": False,
            "title": "",
            "error": err_str
        }

