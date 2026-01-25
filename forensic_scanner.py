#!/usr/bin/env python3
"""
Forensic Scanner - Scans unallocated disk space for deleted files
"""
import sys
import json
import os

try:
    import win32file
    import win32con
    HAS_WIN32 = True
except ImportError:
    HAS_WIN32 = False
    print(json.dumps({
        'success': False,
        'error': 'pywin32 not installed. Run: pip install pywin32'
    }))
    sys.exit(1)

# File signatures for common file types
FILE_SIGNATURES = {
    'JPEG': b'\xFF\xD8\xFF',
    'PNG': b'\x89\x50\x4E\x47\x0D\x0A\x1A\x0A',
    'PDF': b'\x25\x50\x44\x46',
    'ZIP': b'\x50\x4B\x03\x04',
    'DOCX': b'\x50\x4B\x03\x04',  # DOCX is ZIP-based
    'MP4': b'\x00\x00\x00\x18\x66\x74\x79\x70',
    'MP3': b'\xFF\xFB',
    'EXE': b'\x4D\x5A',  # MZ header
}

def read_raw_sectors(drive_letter, start_sector, count):
    """Read raw sectors from drive"""
    try:
        handle = win32file.CreateFile(
            f'\\\\.\\{drive_letter}:',
            win32con.GENERIC_READ,
            win32con.FILE_SHARE_READ | win32con.FILE_SHARE_WRITE,
            None,
            win32con.OPEN_EXISTING,
            0,
            None
        )
        
        # Seek to sector
        win32file.SetFilePointer(handle, start_sector * 512, win32file.FILE_BEGIN)
        
        # Read sectors
        result, data = win32file.ReadFile(handle, count * 512)
        win32file.CloseHandle(handle)
        
        return data
    except Exception as e:
        raise Exception(f"Failed to read sectors: {e}")

def find_file_signatures(data, offset_base=0):
    """Find file signatures in data"""
    found = []
    
    for file_type, signature in FILE_SIGNATURES.items():
        offset = 0
        while True:
            offset = data.find(signature, offset)
            if offset == -1:
                break
            
            found.append({
                'type': file_type,
                'offset': offset_base + offset,
                'sector': (offset_base + offset) // 512,
                'signature': signature.hex()
            })
            offset += 1
    
    return found

def scan_unallocated_space(drive, sector_start=1000, sector_count=10000):
    """Scan unallocated space for deleted files"""
    try:
        print(f"Scanning {drive}: sectors {sector_start} to {sector_start + sector_count}...", file=sys.stderr)
        
        # Read data in chunks
        chunk_size = 1000  # sectors per chunk
        all_findings = []
        
        for chunk_start in range(sector_start, sector_start + sector_count, chunk_size):
            remaining = min(chunk_size, sector_start + sector_count - chunk_start)
            
            try:
                data = read_raw_sectors(drive, chunk_start, remaining)
                findings = find_file_signatures(data, chunk_start * 512)
                all_findings.extend(findings)
                
                # Progress
                progress = ((chunk_start - sector_start) / sector_count) * 100
                print(f"Progress: {progress:.1f}%", file=sys.stderr)
                
            except Exception as e:
                print(f"Error reading chunk at sector {chunk_start}: {e}", file=sys.stderr)
                continue
        
        # Deduplicate and summarize
        summary = {}
        for finding in all_findings:
            ftype = finding['type']
            summary[ftype] = summary.get(ftype, 0) + 1
        
        return {
            'success': True,
            'drive': drive,
            'sectors_scanned': sector_count,
            'files_found': len(all_findings),
            'summary': summary,
            'findings': all_findings[:100]  # Limit to first 100 for performance
        }
        
    except Exception as e:
        return {
            'success': False,
            'error': str(e)
        }

if __name__ == '__main__':
    import argparse
    
    parser = argparse.ArgumentParser(description='Forensic disk scanner')
    parser.add_argument('--drive', default='C', help='Drive letter (default: C)')
    parser.add_argument('--start', type=int, default=1000, help='Start sector')
    parser.add_argument('--count', type=int, default=10000, help='Number of sectors to scan')
    
    args = parser.parse_args()
    
    result = scan_unallocated_space(args.drive, args.start, args.count)
    print(json.dumps(result, indent=2))
