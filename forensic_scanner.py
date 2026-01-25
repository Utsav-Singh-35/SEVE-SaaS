#!/usr/bin/env python3
"""
Forensic Scanner - Scans raw disk sectors for deleted files
"""
import sys
import json
import argparse

try:
    import win32file
    import win32con
except ImportError:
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
    'GIF': b'\x47\x49\x46\x38',
    'BMP': b'\x42\x4D',
    'MP3': b'\xFF\xFB',
    'MP4': b'\x00\x00\x00\x18\x66\x74\x79\x70',
    'DOC': b'\xD0\xCF\x11\xE0\xA1\xB1\x1A\xE1',
    'DOCX': b'\x50\x4B\x03\x04\x14\x00\x06\x00',
    'XLS': b'\xD0\xCF\x11\xE0\xA1\xB1\x1A\xE1',
    'EXE': b'\x4D\x5A',
}

def read_raw_sectors(drive_letter, start_sector, count):
    """Read raw disk sectors"""
    try:
        # Validate drive letter
        if not drive_letter or len(drive_letter) != 1 or not drive_letter.isalpha():
            raise ValueError(f"Invalid drive letter: {drive_letter}")
        
        drive_path = f'\\\\.\\{drive_letter.upper()}:'
        
        try:
            handle = win32file.CreateFile(
                drive_path,
                win32con.GENERIC_READ,
                win32con.FILE_SHARE_READ | win32con.FILE_SHARE_WRITE,
                None,
                win32con.OPEN_EXISTING,
                0,
                None
            )
        except Exception as e:
            if 'Access is denied' in str(e):
                raise PermissionError(f"Access denied to drive {drive_letter}:. Run as Administrator.")
            elif 'The system cannot find the file specified' in str(e):
                raise FileNotFoundError(f"Drive {drive_letter}: not found or not accessible.")
            else:
                raise Exception(f"Failed to open drive {drive_letter}:: {str(e)}")
        
        try:
            # Seek to start sector
            win32file.SetFilePointer(handle, start_sector * 512, win32file.FILE_BEGIN)
            
            # Read sectors
            data = win32file.ReadFile(handle, count * 512)[1]
            
            return data
        finally:
            win32file.CloseHandle(handle)
    
    except PermissionError as e:
        raise e
    except FileNotFoundError as e:
        raise e
    except Exception as e:
        raise Exception(f"Error reading sectors: {str(e)}")

def find_signatures(data, start_sector):
    """Find file signatures in raw data"""
    found = []
    
    for ftype, sig in FILE_SIGNATURES.items():
        offset = 0
        while True:
            offset = data.find(sig, offset)
            if offset == -1:
                break
            
            # Calculate actual sector and offset
            sector = start_sector + (offset // 512)
            sector_offset = offset % 512
            
            found.append({
                'type': ftype,
                'sector': sector,
                'offset': sector_offset,
                'absolute_offset': offset
            })
            
            offset += 1
    
    return found

def scan_unallocated(drive, sector_start, sector_count):
    """Scan unallocated space for deleted files"""
    try:
        print(f"Progress: 0% - Starting scan of drive {drive}:", file=sys.stderr, flush=True)
        
        data = read_raw_sectors(drive, sector_start, sector_count)
        
        print(f"Progress: 50% - Analyzing {len(data)} bytes", file=sys.stderr, flush=True)
        
        findings = find_signatures(data, sector_start)
        
        print(f"Progress: 100% - Scan complete", file=sys.stderr, flush=True)
        
        # Generate summary
        summary = {}
        for finding in findings:
            ftype = finding['type']
            summary[ftype] = summary.get(ftype, 0) + 1
        
        return {
            'success': True,
            'drive': drive,
            'sectors_scanned': sector_count,
            'bytes_scanned': len(data),
            'files_found': len(findings),
            'findings': findings,
            'summary': summary
        }
    
    except PermissionError as e:
        return {
            'success': False,
            'error': str(e)
        }
    except FileNotFoundError as e:
        return {
            'success': False,
            'error': str(e)
        }
    except Exception as e:
        return {
            'success': False,
            'error': f"Scan failed: {str(e)}"
        }

if __name__ == '__main__':
    parser = argparse.ArgumentParser(description='Forensic disk scanner')
    parser.add_argument('--drive', required=True, help='Drive letter (e.g., C)')
    parser.add_argument('--start', type=int, default=1000, help='Starting sector')
    parser.add_argument('--count', type=int, default=10000, help='Number of sectors to scan')
    
    args = parser.parse_args()
    
    result = scan_unallocated(args.drive, args.start, args.count)
    print(json.dumps(result, indent=2))
