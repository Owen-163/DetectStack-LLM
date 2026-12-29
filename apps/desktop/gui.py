import os as _os, sys as _sys
import importlib.util as _importlib_util

_DESK_DIR = _os.path.dirname(_os.path.abspath(__file__))
_REPO_ROOT = _os.path.dirname(_os.path.dirname(_DESK_DIR))
for _p in (_REPO_ROOT, _os.path.join(_REPO_ROOT, 'apps', 'server')):
    if _p not in _sys.path:
        _sys.path.insert(0, _p)


def _configure_qt_plugin_path() -> None:
    """Point Qt5 to PyQt5's bundled plugins (fixes non-ASCII venv paths and OpenCV Qt plugin conflicts)."""
    current = _os.environ.get("QT_QPA_PLATFORM_PLUGIN_PATH", "").strip()
    if current and _os.path.isdir(current):
        return
    try:
        spec = _importlib_util.find_spec("PyQt5")
    except (ImportError, ValueError):
        return
    if spec is None or not spec.origin:
        return
    pyqt_dir = _os.path.dirname(spec.origin)
    for rel in (("Qt5", "plugins"), ("Qt", "plugins")):
        plugins_dir = _os.path.join(pyqt_dir, *rel)
        platforms_dir = _os.path.join(plugins_dir, "platforms")
        if _os.path.isdir(platforms_dir):
            _os.environ["QT_PLUGIN_PATH"] = plugins_dir
            _os.environ["QT_QPA_PLATFORM_PLUGIN_PATH"] = platforms_dir
            return


_configure_qt_plugin_path()

import sys
import cv2
import numpy as np
import time
from PyQt5 import QtWidgets, uic
from PyQt5.QtCore import Qt
from PyQt5.QtGui import QImage, QPixmap
from PyQt5.QtWidgets import QFileDialog, QMessageBox, QHBoxLayout, QVBoxLayout, QGroupBox, QFormLayout, QDoubleSpinBox, QComboBox, QListWidget, QLabel, QPushButton, QCheckBox, QTextEdit
import glob
from copy import deepcopy
from queue import Queue, Empty
from threading import Thread
import os
import random
from PyQt5.QtCore import QTimer
from detector import perform_detection, get_detector, set_detector_model
from utils import draw_detections, get_color_by_class
from agent import generate_advice
import config

class DetectionSystem(QtWidgets.QMainWindow):
  def __init__(self):
    super().__init__()
    
    # 初始化变量
    self.detector = get_detector()
    self.model = self.detector
    self.model_path = config.MODEL_PATH
    self.image_path = None
    self.image_folder = None
    self.video_path = None
    self.current_source = None
    self.original_image = None
    self.capture = None
    self.image_files = []
    self.current_image_index = -1
    self.current_results = []
    self._advice_epoch = 0
    self._advice_busy = False
    self._has_frame_result = False
    self._closing = False
    self.available_classes = set()
    self.total_frames = 0
    self.current_frame = 0
    self.is_playing = False
    self.is_camera_on = False
    self.is_detecting = False
    
    # 存储每张图片的检测结果
    self.detection_results = {} # {image_path: {'detections': [...], 'inference_time': float}}
    
    # 创建界面
    self.create_ui()
    
    # 连接信号和槽
    self.connect_signals()
    
    # 更新界面状态
    self.update_ui_state()

  def create_ui(self):
    """创建用户界面"""
    try:
      # 创建主布局
      main_layout = QHBoxLayout()
      
      # 创建左侧布局（显示区域）
      left_layout = QVBoxLayout()
      
      # 显示标签
      self.display_label = QLabel()
      self.display_label.setMinimumSize(640, 480)
      self.display_label.setAlignment(Qt.AlignCenter)
      self.display_label.setStyleSheet("border: 1px solid #ccc;")
      left_layout.addWidget(self.display_label)
      
      # 添加上一张/下一张按钮
      nav_layout = QHBoxLayout()
      self.prev_button = QPushButton("上一帧")
      self.next_button = QPushButton("下一帧")
      self.play_button = QPushButton("播放")
      nav_layout.addWidget(self.prev_button)
      nav_layout.addWidget(self.play_button)
      nav_layout.addWidget(self.next_button)
      left_layout.addLayout(nav_layout)
      
      # 添加左侧布局到主布局
      main_layout.addLayout(left_layout)
      
      # 创建右侧布局（控制面板）
      right_layout = QVBoxLayout()
      
      # 添加控制按钮
      control_group = QGroupBox("控制面板")
      control_layout = QVBoxLayout()
      
      # 添加模型选择按钮
      self.select_model_btn = QPushButton("选择模型")
      control_layout.addWidget(self.select_model_btn)
      
      # 添加输入源按钮
      source_group = QGroupBox("输入源")
      source_layout = QVBoxLayout()
      self.select_image_btn = QPushButton("选择图片")
      self.select_folder_btn = QPushButton("选择文件夹")
      self.select_video_btn = QPushButton("选择视频")
      self.start_camera_btn = QPushButton("打开摄像头")
      source_layout.addWidget(self.select_image_btn)
      source_layout.addWidget(self.select_folder_btn)
      source_layout.addWidget(self.select_video_btn)
      source_layout.addWidget(self.start_camera_btn)
      source_group.setLayout(source_layout)
      control_layout.addWidget(source_group)
      
      # 添加设备选择
      device_group = QGroupBox("运行设备")
      device_layout = QHBoxLayout()
      self.cpu_checkbox = QCheckBox("CPU")
      self.gpu_checkbox = QCheckBox("GPU")
      self.cpu_checkbox.setChecked(True) # 默认选择CPU
      device_layout.addWidget(self.cpu_checkbox)
      device_layout.addWidget(self.gpu_checkbox)
      device_group.setLayout(device_layout)
      control_layout.addWidget(device_group)
      
      # 添加精度选择
      precision_group = QGroupBox("精度模式")
      precision_layout = QHBoxLayout()
      self.float_checkbox = QCheckBox("Float")
      self.half_checkbox = QCheckBox("Half")
      self.float_checkbox.setChecked(True) # 默认选择Float
      precision_layout.addWidget(self.float_checkbox)
      precision_layout.addWidget(self.half_checkbox)
      precision_group.setLayout(precision_layout)
      control_layout.addWidget(precision_group)
      
      # 添加阈值调节
      threshold_group = QGroupBox("阈值设置")
      threshold_layout = QFormLayout()
      
      # 置信度阈值
      self.conf_spin = QDoubleSpinBox()
      self.conf_spin.setRange(0.1, 1.0)
      self.conf_spin.setSingleStep(0.05)
      self.conf_spin.setValue(0.5)
      threshold_layout.addRow("置信度阈值:", self.conf_spin)
      
      # IOU阈值
      self.iou_spin = QDoubleSpinBox()
      self.iou_spin.setRange(0.1, 1.0)
      self.iou_spin.setSingleStep(0.05)
      self.iou_spin.setValue(0.45)
      threshold_layout.addRow("IOU阈值:", self.iou_spin)
      
      threshold_group.setLayout(threshold_layout)
      control_layout.addWidget(threshold_group)
      
      # 添加检测按钮
      self.start_detection_btn = QPushButton("开始检测")
      control_layout.addWidget(self.start_detection_btn)
      
      # 设置控制面板布局
      control_group.setLayout(control_layout)
      right_layout.addWidget(control_group)
      
      # 添加类别过滤下拉框
      filter_layout = QHBoxLayout()
      filter_layout.addWidget(QLabel("类别过滤:"))
      self.class_filter_combo = QComboBox()
      self.class_filter_combo.addItem("显示所有")
      filter_layout.addWidget(self.class_filter_combo)
      right_layout.addLayout(filter_layout)
      
      # 添加检测结果显示
      results_group = QGroupBox("检测结果")
      results_layout = QHBoxLayout()
      
      # 类别列表
      class_layout = QVBoxLayout()
      class_layout.addWidget(QLabel("类别"))
      self.class_list = QListWidget()
      class_layout.addWidget(self.class_list)
      results_layout.addLayout(class_layout)
      
      # 置信度列表
      conf_layout = QVBoxLayout()
      conf_layout.addWidget(QLabel("置信度"))
      self.confidence_list = QListWidget()
      conf_layout.addWidget(self.confidence_list)
      results_layout.addLayout(conf_layout)
      
      # 位置列表
      pos_layout = QVBoxLayout()
      pos_layout.addWidget(QLabel("位置"))
      self.position_list = QListWidget()
      pos_layout.addWidget(self.position_list)
      results_layout.addLayout(pos_layout)
      
      results_group.setLayout(results_layout)
      right_layout.addWidget(results_group)
      
      # 添加推理时间显示
      self.inference_time_label = QLabel("推理时间：0 ms")
      right_layout.addWidget(self.inference_time_label)

      self.advice_btn = QPushButton("为当前结果生成 AI 建议")
      self.advice_btn.setEnabled(False)
      right_layout.addWidget(self.advice_btn)
      # 添加AI建议显示
      self.advice_edit = QTextEdit()
      self.advice_edit.setReadOnly(True)
      self.advice_edit.setMaximumHeight(200)
      right_layout.addWidget(self.advice_edit)

      # 添加右侧布局到主布局
      main_layout.addLayout(right_layout)
      
      # 设置主布局
      central_widget = QtWidgets.QWidget()
      central_widget.setLayout(main_layout)
      self.setCentralWidget(central_widget)
      
      # 设置窗口标题和大小
      self.setWindowTitle("DetectStack-LLM Desktop Workstation")
      self.resize(1280, 720)
      
    except Exception as e:
      print(f"创建界面时出错: {str(e)}")
      import traceback
      traceback.print_exc()

  def connect_signals(self):
    """连接所有信号和槽"""
    try:
      # 检测按钮
      self.start_detection_btn.clicked.connect(self.start_detection)
      self.select_model_btn.clicked.connect(self.select_model)
      self.select_image_btn.clicked.connect(self.select_image)
      self.select_folder_btn.clicked.connect(self.select_folder)
      self.select_video_btn.clicked.connect(self.select_video)
      self.start_camera_btn.clicked.connect(self.toggle_camera)
      self.prev_button.clicked.connect(self.on_prev_clicked)
      self.next_button.clicked.connect(self.on_next_clicked)
      self.play_button.clicked.connect(self.play_pause_video)
      self.advice_btn.clicked.connect(self.request_current_advice)
      
      # 设备选择互斥
      self.cpu_checkbox.clicked.connect(lambda: self.gpu_checkbox.setChecked(not self.cpu_checkbox.isChecked()))
      self.gpu_checkbox.clicked.connect(lambda: self.cpu_checkbox.setChecked(not self.cpu_checkbox.isChecked()))
      
      # 精度选择互斥
      self.float_checkbox.clicked.connect(lambda: self.half_checkbox.setChecked(not self.float_checkbox.isChecked()))
      self.half_checkbox.clicked.connect(lambda: self.float_checkbox.setChecked(not self.float_checkbox.isChecked()))
      
      # 类别过滤
      self.class_filter_combo.currentTextChanged.connect(self.update_detection_display)
      
      # 列表点击事件
      self.class_list.itemClicked.connect(self.on_list_item_clicked)
      self.confidence_list.itemClicked.connect(self.on_list_item_clicked)
      self.position_list.itemClicked.connect(self.on_list_item_clicked)
      
      print("信号和槽连接完成")
      
    except Exception as e:
      print(f"连接信号和槽时出错: {str(e)}")

  def on_list_item_clicked(self, item):
    """处理列表项点击事件"""
    try:
      if not self.current_results or self.original_image is None:
        print("没有检测结果或原始图像")
        return
      
      # 获取当前列表项的索引
      sender = self.sender()
      if sender is None:
        return
      index = sender.row(item)
      
      # 获取当前选择的类别过滤
      selected_class = self.class_filter_combo.currentText()
      
      # 获取过滤后的结果
      filtered_results = []
      if selected_class == "显示所有":
        filtered_results = self.current_results
      else:
        filtered_results = [r for r in self.current_results if r['class'] == selected_class]
      
      # 检查索引是否有效
      if not filtered_results or index < 0 or index >= len(filtered_results):
        print(f"无效的索引: {index}, 过滤后的结果数量: {len(filtered_results)}")
        return
      
      try:
        # 阻止信号触发，避免递归
        self.class_list.blockSignals(True)
        self.confidence_list.blockSignals(True)
        self.position_list.blockSignals(True)
        
        # 同步选择状态
        self.class_list.setCurrentRow(index)
        self.confidence_list.setCurrentRow(index)
        self.position_list.setCurrentRow(index)
      finally:
        # 恢复信号
        self.class_list.blockSignals(False)
        self.confidence_list.blockSignals(False)
        self.position_list.blockSignals(False)
      
      # 更新图像显示，高亮选中的检测框
      if self.original_image is not None:
        try:
          display_image = self.original_image.copy()
          draw_detections(display_image, filtered_results, index)
          self.display_frame(cv2.cvtColor(display_image, cv2.COLOR_BGR2RGB))
        except Exception as e:
          print(f"更新图像显示时出错: {str(e)}")
      
    except Exception as e:
      print(f"处理列表项点击事件时出错: {str(e)}")
      import traceback
      traceback.print_exc()

  def update_detection_display(self, highlight_index=-1):
    """更新检测结果显示"""
    try:
      if self.original_image is None:
        return
        
      # 获取当前选择的类别
      selected_class = self.class_filter_combo.currentText()
      
      # 过滤结果
      filtered_results = []
      if selected_class == "显示所有":
        filtered_results = self.current_results
      else:
        filtered_results = [r for r in self.current_results if r['class'] == selected_class]
      
      try:
        # 阻止信号触发，避免递归
        self.class_list.blockSignals(True)
        self.confidence_list.blockSignals(True)
        self.position_list.blockSignals(True)
        
        # 清空列表
        self.class_list.clear()
        self.confidence_list.clear()
        self.position_list.clear()
        
        # 更新列表显示
        for result in filtered_results:
          # 类别
          self.class_list.addItem(result['class'])
          # 置信度
          self.confidence_list.addItem(f"{result['confidence']:.2%}")
          # 位置
          box = result['box']
          pos_text = f"({int(box[0])}, {int(box[1])}, {int(box[2])}, {int(box[3])})"
          self.position_list.addItem(pos_text)
      finally:
        # 恢复信号
        self.class_list.blockSignals(False)
        self.confidence_list.blockSignals(False)
        self.position_list.blockSignals(False)
      
      # 更新图像显示
      if self.original_image is not None:
        display_image = self.original_image.copy()
        if isinstance(highlight_index, int) and 0 <= highlight_index < len(filtered_results):
          draw_detections(display_image, filtered_results, highlight_index)
        else:
          draw_detections(display_image, filtered_results)
        self.display_frame(cv2.cvtColor(display_image, cv2.COLOR_BGR2RGB))
      
    except Exception as e:
      print(f"更新检测显示时出错: {str(e)}")
      import traceback
      traceback.print_exc()

  def process_detection_results(self, results, inference_time):
    """处理检测结果"""
    try:
      print("开始处理检测结果...")
      
      # 更新推理时间
      self.update_inference_time(inference_time)
      print(f"更新推理时间: {inference_time:.2f}ms")
      
      # 更新检测结果
      self.current_results = []
      if results is not None:
        self.current_results = results
        print(f"检测到 {len(self.current_results)} 个目标")
        
      # 更新类别过滤下拉框
      try:
        current_classes = {result['class'] for result in self.current_results}
        print(f"检测到的类别: {current_classes}")
        
        if current_classes != self.available_classes:
          self.available_classes = current_classes
          current_text = self.class_filter_combo.currentText()
          self.class_filter_combo.clear()
          self.class_filter_combo.addItem("显示所有")
          for class_name in sorted(self.available_classes):
            self.class_filter_combo.addItem(class_name)
          print("更新类别过滤下拉框完成")
          
          # 恢复之前的选择
          index = self.class_filter_combo.findText(current_text)
          if index >= 0:
            self.class_filter_combo.setCurrentIndex(index)
      except Exception as e:
        print(f"更新类别过滤时出错: {str(e)}")
      
      try:
        # 更新检测显示
        print("开始更新检测显示...")
        self.update_detection_display()
        print("检测显示更新完成")
      except Exception as e:
        print(f"更新检测显示时出错: {str(e)}")

      # Detection never submits frames or triggers billable advice. The button
      # explicitly requests a single analysis of the current detection snapshot.
      self._has_frame_result = True
      self.advice_btn.setEnabled(not self._advice_busy)

    except Exception as e:
      print(f"处理检测结果时出错: {str(e)}")
      import traceback
      traceback.print_exc()

  def request_current_advice(self):
    if self._advice_busy or not self._has_frame_result or self._closing:
      return
    items = deepcopy(self.current_results)
    epoch = self._advice_epoch
    output = Queue(maxsize=1)
    self._advice_busy = True
    self.advice_btn.setEnabled(False)
    self.advice_edit.setPlainText("正在分析点击时的检测结果…")
    def run():
      try:
        output.put((True, generate_advice(items)))
      except Exception as exc:
        output.put((False, str(exc)))
    def poll():
      if self._closing:
        return
      try:
        success, message = output.get_nowait()
      except Empty:
        QTimer.singleShot(50, poll)
        return
      self._advice_busy = False
      self.advice_btn.setEnabled(self._has_frame_result)
      if epoch == self._advice_epoch:
        self.advice_edit.setPlainText(message if success else f"生成建议失败：{message}")
    Thread(target=run, daemon=True).start()
    QTimer.singleShot(50, poll)

  def select_image(self):
    """选择单张图片"""
    try:
      file_path, _ = QFileDialog.getOpenFileName(
        self,
        "选择图片",
        "",
        "图片文件 (*.jpg *.jpeg *.png *.bmp);;所有文件 (*.*)"
      )
      if file_path:
        # 先重置当前源
        self.reset_source()
        
        # 设置新的图片源
        self.image_path = file_path
        self.current_source = 'image'
        
        # 读取并显示图片
        self.original_image = cv2.imread(file_path)
        if self.original_image is None:
          raise Exception("无法读取图片文件")
        
        # 更新界面
        self.update_ui_state()
        
        # 如果检测器已就绪（含 Mock 模式），执行检测
        if self._is_detector_ready():
          self.start_detection()
    except Exception as e:
      print(f"选择图片时出错: {str(e)}")
      QMessageBox.warning(self, "错误", f"选择图片时出错：{str(e)}")

  def select_folder(self):
    """选择图片文件夹"""
    try:
      folder_path = QFileDialog.getExistingDirectory(
        self,
        "选择图片文件夹"
      )
      if folder_path:
        # 先重置当前源
        self.reset_source()
        
        # 设置新的文件夹源
        self.image_folder = folder_path
        self.current_source = 'folder'
        
        # 获取所有图片文件
        self.image_files = []
        for ext in ('*.jpg', '*.jpeg', '*.png', '*.bmp'):
          self.image_files.extend(glob.glob(os.path.join(folder_path, ext)))
        
        if not self.image_files:
          raise Exception("文件夹中没有支持的图片文件")
        
        # 设置当前图片索引
        self.current_image_index = 0
        
        # 读取第一张图片
        self.original_image = cv2.imread(self.image_files[0])
        if self.original_image is None:
          raise Exception("无法读取图片文件")
        
        # 更新界面
        self.update_ui_state()
        
        # 如果检测器已就绪（含 Mock 模式），执行检测
        if self._is_detector_ready():
          self.start_detection()
    except Exception as e:
      print(f"选择文件夹时出错: {str(e)}")
      QMessageBox.warning(self, "错误", f"选择文件夹时出错：{str(e)}")

  def select_video(self):
    """选择视频文件"""
    try:
      if not self._is_detector_ready():
        QMessageBox.warning(self, "警告", "请先选择模型文件，再打开视频进行检测！")
        return

      file_path, _ = QFileDialog.getOpenFileName(
        self,
        "选择视频文件",
        "",
        "视频文件 (*.mp4 *.avi *.mov);;所有文件 (*.*)"
      )
      
      if file_path:
        print(f"选择视频文件: {file_path}")
        # 先重置当前源
        self.reset_source()
        
        # 打开视频文件
        self.capture = cv2.VideoCapture(file_path)
        if not self.capture.isOpened():
          raise Exception("无法打开视频文件")
          
        # 获取视频信息
        self.total_frames = int(self.capture.get(cv2.CAP_PROP_FRAME_COUNT))
        self.current_frame = 0
        self.video_path = file_path
        self.current_source = 'video'
        self.is_playing = False
        
        print(f"视频总帧数: {self.total_frames}")
        
        # 更新界面状态
        self.update_ui_state()
        
        # 读取第一帧
        if not self.read_and_detect_frame():
          raise Exception("无法读取视频第一帧")
        
    except Exception as e:
      print(f"选择视频文件时出错: {str(e)}")
      QMessageBox.warning(self, "错误", f"选择视频文件时出错：{str(e)}")
      self.reset_source()

  def reset_source(self):
    """重置所有源"""
    try:
      self._advice_epoch += 1
      self._has_frame_result = False
      self.advice_btn.setEnabled(False)
      self.advice_edit.clear()
      # 停止视频播放
      self.is_playing = False
      if hasattr(self, 'play_button'):
        self.play_button.setText("播放")
      
      # 关闭视频/摄像头捕获
      if hasattr(self, 'capture') and self.capture is not None:
        try:
          self.capture.release()
        except Exception as e:
          print(f"释放视频/摄像头捕获时出错: {str(e)}")
        finally:
          self.capture = None
      
      # 重置摄像头状态
      self.is_camera_on = False
      if hasattr(self, 'start_camera_btn'):
        self.start_camera_btn.setText("打开摄像头")
      
      # 释放图像资源
      if self.original_image is not None:
        self.original_image = None
      
      # 重置变量
      self.image_path = None
      self.image_folder = None
      self.video_path = None
      self.current_source = None
      self.image_files = []
      self.current_image_index = -1
      self.total_frames = 0
      self.current_frame = 0
      self.current_results = []
      self.available_classes = set()
      self.detection_results.clear()  # 清空检测结果缓存
      
      # 清空显示
      if hasattr(self, 'display_label'):
        self.display_label.clear()
      if hasattr(self, 'class_list'):
        self.class_list.clear()
      if hasattr(self, 'confidence_list'):
        self.confidence_list.clear()
      if hasattr(self, 'position_list'):
        self.position_list.clear()
      if hasattr(self, 'class_filter_combo'):
        self.class_filter_combo.clear()
        self.class_filter_combo.addItem("显示所有")
      if hasattr(self, 'inference_time_label'):
        self.inference_time_label.setText("推理时间：0 ms")
      
      # 强制进行垃圾回收
      import gc
      gc.collect()
      
    except Exception as e:
      print(f"重置源时出错: {str(e)}")
      import traceback
      traceback.print_exc()

  def read_and_detect_frame(self):
    """读取并检测当前帧"""
    try:
      if not self.capture or not self.capture.isOpened():
        return False
        
      # 读取当前帧
      ret, frame = self.capture.read()
      if not ret:
        print("无法读取视频帧")
        return False
        
      # 保存原始图像
      self.original_image = frame
      
      # 执行检测
      print(f"处理视频帧 {self.current_frame + 1}/{self.total_frames}")
      detections, inference_time = perform_detection(frame, conf=self.conf_spin.value(), iou=self.iou_spin.value(), device='cpu' if self.cpu_checkbox.isChecked() else 'cuda', half=self.half_checkbox.isChecked())
      
      # 更新检测信息
      if detections is not None:
        self.process_detection_results(detections, inference_time)
      
      # 更新进度信息
      self.setWindowTitle(f"目标检测系统 - {os.path.basename(self.video_path)} "
               f"({self.current_frame + 1}/{self.total_frames})")
      
      return True
      
    except Exception as e:
      print(f"读取视频帧时出错: {str(e)}")
      return False

  def next_frame(self):
    """显示下一帧"""
    if self.current_source != 'video' or not self.capture:
      return
      
    if self.current_frame < self.total_frames - 1:
      self.current_frame += 1
      self.capture.set(cv2.CAP_PROP_POS_FRAMES, self.current_frame)
      self.read_and_detect_frame()

  def previous_frame(self):
    """显示上一帧"""
    if self.current_source != 'video' or not self.capture:
      return
      
    if self.current_frame > 0:
      self.current_frame -= 1
      self.capture.set(cv2.CAP_PROP_POS_FRAMES, self.current_frame)
      self.read_and_detect_frame()

  def play_pause_video(self):
    """播放/暂停视频"""
    if self.current_source != 'video' or not self.capture:
      return
      
    self.is_playing = not self.is_playing
    if self.is_playing:
      self.play_button.setText("暂停")
      self.play_video()
    else:
      self.play_button.setText("播放")

  def play_video(self):
    """播放视频"""
    if not self.is_playing or self.current_source != 'video':
      return
      
    if self.current_frame < self.total_frames - 1:
      self.next_frame()
      # 使用QTimer延时继续播放
      QTimer.singleShot(int(1000/30), self.play_video)  # 30fps
    else:
      self.is_playing = False
      self.play_button.setText("播放")

  def toggle_camera(self):
    """切换摄像头状态"""
    try:
      if not hasattr(self, 'is_camera_on'):
        self.is_camera_on = False
      
      if not self.is_camera_on:
        if not self._is_detector_ready():
          QMessageBox.warning(self, "警告", "请先选择模型文件，再打开摄像头进行检测！")
          return

        # 打开摄像头
        self.reset_source()
        self.capture = cv2.VideoCapture(0)  # 使用默认摄像头
        
        if not self.capture.isOpened():
          raise Exception("无法打开摄像头")
        
        # 设置摄像头状态
        self.is_camera_on = True
        self.current_source = 'camera'
        self.start_camera_btn.setText("关闭摄像头")
        
        # 开始摄像头检测
        self.process_camera_frame()
      else:
        # 关闭摄像头
        self.reset_source()
        self.is_camera_on = False
        self.start_camera_btn.setText("打开摄像头")
        
    except Exception as e:
      print(f"切换摄像头状态时出错: {str(e)}")
      QMessageBox.warning(self, "错误", f"切换摄像头状态时出错：{str(e)}")
      self.reset_source()

  def process_camera_frame(self):
    """处理摄像头帧"""
    try:
      if not self.is_camera_on:
        return
      if self.capture is None or not self.capture.isOpened():
        raise RuntimeError("摄像头已关闭")
      
      # 读取摄像头帧
      ret, frame = self.capture.read()
      if not ret:
        raise RuntimeError("无法读取摄像头帧")
      
      # 保存原始图像
      self.original_image = frame
      
      # 执行检测
      detections, inference_time = perform_detection(frame, conf=self.conf_spin.value(), iou=self.iou_spin.value(), device='cpu' if self.cpu_checkbox.isChecked() else 'cuda', half=self.half_checkbox.isChecked())
      
      # 更新检测信息
      if detections is not None:
        self.process_detection_results(detections, inference_time)
      
      # 设置下一帧的处理
      if self.is_camera_on:
        QTimer.singleShot(1, self.process_camera_frame)  # 尽可能快地处理下一帧
      
    except Exception as e:
      self.reset_source()
      self.update_ui_state()
      self.statusBar().showMessage(f"摄像头已停止：{e}。可重新打开摄像头。")

  def display_frame(self, frame):
    """显示帧"""
    try:
      if frame is None:
        return
        
      height, width, channel = frame.shape
      bytes_per_line = 3 * width
      
      # 创建QImage
      q_image = QImage(frame.data, width, height, bytes_per_line, QImage.Format_RGB888)
      
      # 创建QPixmap并设置到QLabel
      pixmap = QPixmap.fromImage(q_image)
      
      # 获取label的大小
      label_size = self.display_label.size()
      
      # 缩放图片以适应显示区域
      scaled_pixmap = pixmap.scaled(label_size, Qt.KeepAspectRatio, Qt.SmoothTransformation)
      
      # 设置图片
      self.display_label.setPixmap(scaled_pixmap)
      
    except Exception as e:
      print(f"显示图像时出错: {str(e)}")

  def _is_detector_ready(self) -> bool:
    """Return True when the active detector is ready (including Mock mode without a weight file)."""
    return (self.detector is not None and self.detector.is_ready()) or bool(
      self.model_path and os.path.isfile(self.model_path)
    )

  def select_model(self):
    """选择模型文件"""
    try:
      file_path, _ = QFileDialog.getOpenFileName(
        self,
        "选择模型文件",
        "",
        "模型文件 (*.onnx *.pt);;ONNX 模型 (*.onnx);;PyTorch 权重 (*.pt);;所有文件 (*.*)"
      )
      
      if file_path:
        try:
          device = 'cpu' if self.cpu_checkbox.isChecked() else 'cuda'
          half = self.half_checkbox.isChecked()
          self.detector = set_detector_model(file_path, backend="auto", device=device, half=half)
          self.model = self.detector
          self.model_path = file_path
          self._advice_epoch += 1
          self._has_frame_result = False
          self.advice_btn.setEnabled(False)
          self.advice_edit.clear()
          self.detection_results.clear()
          self.update_ui_state()
          QMessageBox.information(self, "成功", "模型加载成功！")
        except Exception as e:
          # Keep the last working detector if preparation failed.
          self.update_ui_state()
          QMessageBox.warning(self, "错误", f"模型加载失败：{str(e)}")
          
    except Exception as e:
      print(f"选择模型时出错: {str(e)}")
      QMessageBox.warning(self, "错误", f"选择模型时出错：{str(e)}")

  def start_detection(self):
    """开始检测"""
    try:
      print("\n=== 开始新的检测任务 ===")
      
      if not self.image_path and not self.image_folder and not self.video_path and not self.current_source == 'camera':
        QMessageBox.warning(self, "警告", "请先选择输入源！")
        return
      is_model_ready = self._is_detector_ready()
      if not is_model_ready:
        QMessageBox.warning(self, "警告", "请先选择模型文件！")
        return
        
      if self.original_image is None:
        raise Exception("没有可用的图像")
        
      # 检查设备和精度选择
      if not (self.cpu_checkbox.isChecked() or self.gpu_checkbox.isChecked()):
        QMessageBox.warning(self, "警告", "请选择运行设备(CPU/GPU)")
        return
      if not (self.half_checkbox.isChecked() or self.float_checkbox.isChecked()):
        QMessageBox.warning(self, "警告", "请选择精度模式(Half/Float)")
        return
      device = 'cpu' if self.cpu_checkbox.isChecked() else 'cuda'
      half = self.half_checkbox.isChecked()
      print(f"检测参数设置: device={device}, half={half}, conf={self.conf_spin.value()}, iou={self.iou_spin.value()}")
        
      self.is_detecting = True
      self.update_ui_state()
      
      if self.current_source == 'image':
        print(f"处理单张图片: {self.image_path}")
        # 读取图片
        self.original_image = cv2.imread(self.image_path)
        if self.original_image is None:
          raise Exception("无法读取图片")
        
        print(f"图像尺寸: {self.original_image.shape}")
        
        # 执行检测
        print("开始执行检测...")
        detections, inference_time = perform_detection(self.original_image, conf=self.conf_spin.value(), iou=self.iou_spin.value(), device=device, half=half)
        print(f"检测完成，用时: {inference_time:.2f}ms")
        
        # 更新检测信息
        if detections is not None:
          print("更新检测结果显示...")
          self.process_detection_results(detections, inference_time)
          # 缓存检测结果
          self.detection_results[self.image_path] = {
            'detections': detections,
            'inference_time': inference_time
          }
        else:
          print("检测返回空结果")
          
      elif self.current_source == 'folder':
        if self.image_files and 0 <= self.current_image_index < len(self.image_files):
          current_image_path = self.image_files[self.current_image_index]
          print(f"处理文件夹图片: {current_image_path}")
          
          # 读取图片
          self.original_image = cv2.imread(current_image_path)
          if self.original_image is None:
            raise Exception(f"无法读取图片：{current_image_path}")
          
          print(f"图像尺寸: {self.original_image.shape}")
          
          # 执行检测
          print("开始执行检测...")
          detections, inference_time = perform_detection(self.original_image, conf=self.conf_spin.value(), iou=self.iou_spin.value(), device=device, half=half)
          print(f"检测完成，用时: {inference_time:.2f}ms")
          
          # 更新检测信息
          if detections is not None:
            print("更新检测结果显示...")
            self.process_detection_results(detections, inference_time)
            # 缓存检测结果
            self.detection_results[current_image_path] = {
              'detections': detections,
              'inference_time': inference_time
            }
          else:
            print("检测返回空结果")
        else:
          print("没有有效的图片可以检测")
          
    except Exception as e:
      print(f"检测过程发生错误: {str(e)}")
      import traceback
      traceback.print_exc()
      QMessageBox.warning(self, "错误", f"检测过程发生错误：{str(e)}")
    finally:
      print("=== 检测任务结束 ===\n")
      self.is_detecting = False
      self.update_ui_state()

  def update_inference_time(self, time_ms):
    """更新推理时间显示"""
    self.inference_time_label.setText(f"{time_ms:.2f} ms")

  def update_detection_table(self, results):
    """更新检测结果表格"""
    self.current_results = results
    self.update_detection_display()
    
    # 更新类别过滤下拉框
    current_classes = {result['class'] for result in results}
    if current_classes != self.available_classes:
      self.available_classes = current_classes
      current_text = self.class_filter_combo.currentText()
      self.class_filter_combo.clear()
      self.class_filter_combo.addItem("显示所有")
      for class_name in sorted(self.available_classes):
        self.class_filter_combo.addItem(class_name)
      # 恢复之前的选择
      index = self.class_filter_combo.findText(current_text)
      if index >= 0:
        self.class_filter_combo.setCurrentIndex(index)

  def load_and_display_image(self):
    """加载并显示图片"""
    if self.image_path:
      try:
        # 使用numpy和opencv结合的方式读取图片
        import numpy as np
        with open(self.image_path, 'rb') as f:
          image_array = np.frombuffer(f.read(), np.uint8)
          image = cv2.imdecode(image_array, cv2.IMREAD_COLOR)
        
        if image is None:
          QMessageBox.warning(self, "警告", "无法读取图片文件！")
          return
          
        # 转换颜色空间
        image = cv2.cvtColor(image, cv2.COLOR_BGR2RGB)
        
        # 调整图片大小以适应显示区域
        h, w, ch = image.shape
        display_w = self.display_label.width()
        display_h = self.display_label.height()
        
        # 保持宽高比
        scale = min(display_w/w, display_h/h)
        new_w = int(w * scale)
        new_h = int(h * scale)
        
        image = cv2.resize(image, (new_w, new_h))
        
        # 转换为QImage并显示
        bytes_per_line = ch * new_w
        qt_image = QImage(image.data, new_w, new_h, bytes_per_line, QImage.Format_RGB888)
        self.display_label.setPixmap(QPixmap.fromImage(qt_image))
      except Exception as e:
        QMessageBox.warning(self, "错误", f"读取图片时发生错误：{str(e)}")
        
  def stop_detection(self):
    """停止检测"""
    if self.is_detecting:
      self.is_detecting = False
      self.update_ui_state()
      QMessageBox.information(self, "提示", "检测已停止")

  def export_results(self):
    """导出检测结果"""
    if not self.current_results:
      QMessageBox.warning(self, "警告", "没有可导出的检测结果！")
      return
      
    # 选择保存路径
    file_path, _ = QFileDialog.getSaveFileName(
      self,
      "导出结果",
      "",
      "CSV文件 (*.csv);;所有文件 (*.*)"
    )
    
    if file_path:
      try:
        import csv
        with open(file_path, 'w', newline='', encoding='utf-8') as f:
          writer = csv.writer(f)
          # 写入表头
          writer.writerow(['类别', '置信度', '位置(x1,y1,x2,y2)'])
          # 写入数据
          for result in self.current_results:
            box = result['box']
            writer.writerow([
              result['class'],
              f"{result['confidence']:.4f}",
              f"{box[0]:.1f},{box[1]:.1f},{box[2]:.1f},{box[3]:.1f}"
            ])
        QMessageBox.information(self, "成功", "检测结果已成功导出！")
      except Exception as e:
        QMessageBox.warning(self, "错误", f"导出结果时发生错误：{str(e)}")

  def update_ui_state(self):
    """更新UI状态"""
    try:
      # 获取当前状态
      is_model_loaded = self._is_detector_ready()
      is_source_selected = bool(self.image_path or self.image_folder or self.video_path or self.current_source == 'camera')
      is_folder_mode = self.current_source == 'folder'
      is_video_mode = self.current_source == 'video'
      
      # 更新检测按钮状态
      self.start_detection_btn.setEnabled(is_model_loaded and is_source_selected and not self.is_detecting)
      
      # 更新导航按钮状态
      if hasattr(self, 'prev_button'):
        self.prev_button.setEnabled((is_folder_mode and len(self.image_files) > 1) or 
                     (is_video_mode and self.current_frame > 0))
      if hasattr(self, 'next_button'):
        self.next_button.setEnabled((is_folder_mode and len(self.image_files) > 1) or 
                     (is_video_mode and self.current_frame < self.total_frames - 1))
      
      # 更新播放按钮状态和文本
      if hasattr(self, 'play_button'):
        self.play_button.setEnabled(is_video_mode)
        self.play_button.setVisible(is_video_mode)
        if is_video_mode:
          self.play_button.setText("暂停" if self.is_playing else "播放")
      
      # 更新源选择按钮状态
      self.select_image_btn.setEnabled(not self.is_detecting)
      self.select_folder_btn.setEnabled(not self.is_detecting)
      self.select_video_btn.setEnabled(not self.is_detecting)
      self.select_model_btn.setEnabled(not self.is_detecting)
      self.start_camera_btn.setEnabled(not self.is_detecting)
      
      # 更新参数设置状态
      self.cpu_checkbox.setEnabled(not self.is_detecting)
      self.gpu_checkbox.setEnabled(not self.is_detecting)
      self.float_checkbox.setEnabled(not self.is_detecting)
      self.half_checkbox.setEnabled(not self.is_detecting)
      self.conf_spin.setEnabled(not self.is_detecting)
      self.iou_spin.setEnabled(not self.is_detecting)
      
      # 更新窗口标题
      if is_folder_mode and self.image_files:
        current_file = os.path.basename(self.image_files[self.current_image_index])
        self.setWindowTitle(f"目标检测系统 - {current_file} ({self.current_image_index + 1}/{len(self.image_files)})")
      elif is_video_mode:
        self.setWindowTitle(f"目标检测系统 - {os.path.basename(self.video_path)} "
                 f"({self.current_frame + 1}/{self.total_frames})")
      else:
        self.setWindowTitle("DetectStack-LLM Desktop Workstation")
        
    except Exception as e:
      print(f"更新UI状态时出错: {str(e)}")

  def closeEvent(self, event):
    """关闭窗口时的处理"""
    try:
      # 确保正确释放资源
      self._closing = True
      self.reset_source()
      event.accept()
    except Exception as e:
      print(f"关闭窗口时出错: {str(e)}")
      event.accept()

  def on_prev_clicked(self):
    """处理上一个按钮点击"""
    if self.current_source == 'folder':
      self.previous_image()
    elif self.current_source == 'video':
      self.previous_frame()

  def on_next_clicked(self):
    """处理下一个按钮点击"""
    if self.current_source == 'folder':
      self.next_image()
    elif self.current_source == 'video':
      self.next_frame()

  def next_image(self):
    """显示下一张图片"""
    try:
      if self.current_source != 'folder' or not self.image_files:
        return
        
      if self.current_image_index < len(self.image_files) - 1:
        self.current_image_index += 1
        image_path = self.image_files[self.current_image_index]
        print(f"加载下一张图片: {image_path}")
        
        # 读取图片
        self.original_image = cv2.imread(image_path)
        if self.original_image is None:
          raise Exception(f"无法读取图片：{image_path}")
        
        # 检查是否有缓存的检测结果
        if image_path in self.detection_results:
          print("使用缓存的检测结果")
          cached_result = self.detection_results[image_path]
          self.process_detection_results(cached_result['detections'], cached_result['inference_time'])
        elif self._is_detector_ready():
          print("对新图片执行检测...")
          self.start_detection()
        else:
          print("显示原始图片（未加载模型）")
          self.display_frame(cv2.cvtColor(self.original_image, cv2.COLOR_BGR2RGB))
        
        self.update_ui_state()
        
    except Exception as e:
      print(f"切换下一张图片时出错: {str(e)}")
      import traceback
      traceback.print_exc()
      QMessageBox.warning(self, "错误", f"切换下一张图片时出错：{str(e)}")

  def previous_image(self):
    """显示上一张图片"""
    try:
      if self.current_source != 'folder' or not self.image_files:
        return
        
      if self.current_image_index > 0:
        self.current_image_index -= 1
        image_path = self.image_files[self.current_image_index]
        print(f"加载上一张图片: {image_path}")
        
        # 读取图片
        self.original_image = cv2.imread(image_path)
        if self.original_image is None:
          raise Exception(f"无法读取图片：{image_path}")
        
        # 检查是否有缓存的检测结果
        if image_path in self.detection_results:
          print("使用缓存的检测结果")
          cached_result = self.detection_results[image_path]
          self.process_detection_results(cached_result['detections'], cached_result['inference_time'])
        elif self._is_detector_ready():
          print("对新图片执行检测...")
          self.start_detection()
        else:
          print("显示原始图片（未加载模型）")
          self.display_frame(cv2.cvtColor(self.original_image, cv2.COLOR_BGR2RGB))
        
        self.update_ui_state()
        
    except Exception as e:
      print(f"切换上一张图片时出错: {str(e)}")
      import traceback
      traceback.print_exc()
      QMessageBox.warning(self, "错误", f"切换上一张图片时出错：{str(e)}")

def main():
  _configure_qt_plugin_path()
  app = QtWidgets.QApplication(sys.argv)
  window = DetectionSystem()
  window.show()
  sys.exit(app.exec_())

if __name__ == '__main__':
  main()