"""Create a ZIP importable by SmartMigrate from the bundled demo sources."""

from pathlib import Path
import sys
from verify_demo import archive_demo

if __name__ == '__main__':
    destination = Path(sys.argv[1]) if len(sys.argv) > 1 else Path('smart-postal-demo.zip')
    destination.write_bytes(archive_demo())
    print(destination.resolve())
