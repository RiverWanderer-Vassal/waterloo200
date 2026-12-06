import subprocess, re, json, os
T='/tmp/vid/takes'; N='/tmp/vid/nar'; E='/tmp/vid/edit'
def dur(f): return float(subprocess.check_output(['ffprobe','-v','error','-show_entries','format=duration','-of','csv=p=0',f]).decode())
def run(a): subprocess.run(a, check=True)
FONT='/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'; FONTB='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
takes={'s01':['s01'],'s02':['s02a','HELP'],'s03':['s03a','s03b'],'s04':['s04'],'s05':['s05'],'s06':['s06a','s06b'],'s07':['s07'],'s08':['s08'],'s09':['s09'],'s10':['s10'],'s10b':['s10b'],'s11':['s11']}
texts=dict(l.rstrip('\n').split('|',1) for l in open(f'{N}/scenes.txt') if '|' in l)
# help clip: 7 s from the scroll
help_src=[os.path.join('/tmp/vid/help/rec',f) for f in os.listdir('/tmp/vid/help/rec')][0]
run(['ffmpeg','-hide_banner','-loglevel','error','-y','-ss','1.0','-t','7','-i',help_src,'-vf','fps=30,scale=1920:1080,format=yuv420p','-c:v','libx264','-crf','16','-preset','veryfast',f'{E}/HELP.mp4'])
srt=[]; t0=0.0; parts=[]
def ts(x): h=int(x//3600); m=int(x%3600//60); s=x%60; return f'{h:02d}:{m:02d}:{s:06.3f}'.replace('.',',')
for sid in sorted(takes):
    files=[f'{E}/HELP.mp4' if t=='HELP' else f'{T}/{t}.mp4' for t in takes[sid]]
    lst=f'{E}/{sid}.txt'; open(lst,'w').write(''.join(f"file '{f}'\n" for f in files))
    run(['ffmpeg','-hide_banner','-loglevel','error','-y','-f','concat','-safe','0','-i',lst,'-c','copy',f'{E}/{sid}-raw.mp4'])
    v=dur(f'{E}/{sid}-raw.mp4'); a=dur(f'{N}/{sid}.wav')
    target_audio=a+0.3
    speed=1.0
    if v > a+4: speed=min(1.5, v/(a+4))
    vs=v/speed
    L=max(vs, a+1.0) + (4.0 if sid=='s11' else 0)
    vf=f'setpts=PTS/{speed},tpad=stop_mode=clone:stop_duration={L-vs+0.1:.3f},trim=duration={L:.3f}'
    if sid=='s01':
        vf+=(f",drawbox=x=0:y=380:w=1920:h=300:color=black@0.62:t=fill:enable='lt(t,4.5)'"
             f",drawtext=fontfile={FONTB}:text='Waterloo 200 for Vassal':fontsize=84:fontcolor=white:x=(w-tw)/2:y=430:enable='lt(t,4.5)'"
             f",drawtext=fontfile={FONT}:text='A guide for testers  ·  v0.34.14':fontsize=46:fontcolor=white:x=(w-tw)/2:y=560:enable='lt(t,4.5)'")
    if sid=='s11':
        st=a+0.5
        vf+=(f",drawbox=x=0:y=360:w=1920:h=360:color=black@0.66:t=fill:enable='gte(t,{st:.2f})'"
             f",drawtext=fontfile={FONTB}:text='Thank you for testing':fontsize=76:fontcolor=white:x=(w-tw)/2:y=405:enable='gte(t,{st:.2f})'"
             f",drawtext=fontfile={FONT}:text='Report a problem or an idea\\: Help > Report an issue or request':fontsize=42:fontcolor=white:x=(w-tw)/2:y=525:enable='gte(t,{st:.2f})'"
             f",drawtext=fontfile={FONT}:text='Reports\\: github.com/RiverWanderer-Vassal/vassal-module-issues':fontsize=36:fontcolor=white@0.9:x=(w-tw)/2:y=600:enable='gte(t,{st:.2f})'")
    vf+=f",fade=t=in:st=0:d=0.25,fade=t=out:st={L-0.25:.3f}:d=0.25"
    run(['ffmpeg','-hide_banner','-loglevel','error','-y','-i',f'{E}/{sid}-raw.mp4','-i',f'{N}/{sid}.wav','-filter_complex',
         f'[0:v]{vf}[v];[1:a]adelay=300|300,apad,atrim=duration={L:.3f},aresample=48000[a]','-map','[v]','-map','[a]',
         '-r','30','-c:v','libx264','-crf','18','-preset','medium','-pix_fmt','yuv420p','-c:a','aac','-b:a','192k','-ac','2',f'{E}/{sid}.mp4'])
    parts.append(f'{E}/{sid}.mp4')
    # captions: sentences timed by length
    sents=[s.strip() for s in re.split(r'(?<=[.?!])\s+', texts[sid]) if s.strip()]
    tot=sum(len(s) for s in sents); c=t0+0.3
    for s in sents:
        d=a*len(s)/tot; srt.append((c, c+d, s)); c+=d
    print(sid, f'video {v:.1f}s speed {speed:.2f} narration {a:.1f}s scene {L:.1f}s')
    t0+=L
open(f'{E}/all.txt','w').write(''.join(f"file '{p}'\n" for p in parts))
with open(f'{E}/captions.srt','w') as f:
    for i,(a,b,s) in enumerate(srt,1): f.write(f'{i}\n{ts(a)} --> {ts(b)}\n{s}\n\n')
run(['ffmpeg','-hide_banner','-loglevel','error','-y','-f','concat','-safe','0','-i',f'{E}/all.txt','-c','copy',f'{E}/joined.mp4'])
run(['ffmpeg','-hide_banner','-loglevel','error','-y','-i',f'{E}/joined.mp4','-i',f'{E}/captions.srt','-map','0:v','-map','0:a','-map','1',
     '-c:v','copy','-c:a','aac','-b:a','192k','-af','loudnorm=I=-16:TP=-1.5:LRA=11','-c:s','mov_text','-metadata:s:s:0','language=eng','-movflags','+faststart',f'{E}/final.mp4'])
print('total', round(t0,1))
